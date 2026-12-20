package com.archieapps.relay.data.repository

import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.data.local.db.AttachmentDao
import com.archieapps.relay.data.local.db.AttachmentEntity
import com.archieapps.relay.data.local.db.ListItemDao
import com.archieapps.relay.data.local.db.ListItemEntity
import com.archieapps.relay.data.local.db.LocalSyncStatus
import com.archieapps.relay.data.local.db.LocalUploadStatus
import com.archieapps.relay.sync.Arrival
import com.archieapps.relay.data.local.db.MessageDao
import com.archieapps.relay.data.local.db.MessageEntity
import com.archieapps.relay.data.local.db.MessageEntityWithChildren
import com.archieapps.relay.data.local.db.nowMs
import com.archieapps.relay.data.local.db.parseRemoteDate
import com.archieapps.relay.data.remote.AddListItemRequest
import com.archieapps.relay.data.remote.ApiService
import com.archieapps.relay.data.remote.ChecklistItemRequest
import com.archieapps.relay.data.remote.CreateChecklistRequest
import com.archieapps.relay.data.remote.CreateMessageRequest
import com.archieapps.relay.data.remote.CreateUploadRequest
import com.archieapps.relay.data.remote.AttachmentMutationResponse
import com.archieapps.relay.data.remote.BulkAttachmentIdsRequest
import com.archieapps.relay.data.remote.BulkMoveAttachmentsRequest
import com.archieapps.relay.data.remote.MoveAttachmentRequest
import com.archieapps.relay.data.remote.MoveMessageRequest
import com.archieapps.relay.data.remote.RenameAttachmentRequest
import com.archieapps.relay.data.remote.RemoteAttachment
import com.archieapps.relay.data.remote.RemoteListItem
import com.archieapps.relay.data.remote.RemoteMessage
import com.archieapps.relay.data.remote.ReorderListItemsRequest
import com.archieapps.relay.data.remote.UpdateListItemRequest
import com.archieapps.relay.data.remote.requireBody
import com.archieapps.relay.data.remote.requireSuccess
import com.archieapps.relay.sync.NetworkMonitor
import com.archieapps.relay.sync.SyncQueueRepository
import com.archieapps.relay.sync.SyncScheduler
import com.archieapps.relay.ui.model.Attachment
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.model.Message
import com.archieapps.relay.ui.model.PendingAttachment
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import kotlin.math.min

@OptIn(ExperimentalCoroutinesApi::class)
private const val GCM_OVERHEAD_BYTES = 12L + 16L

fun plainSize(encryptedSize: Long): Long = (encryptedSize - GCM_OVERHEAD_BYTES).coerceAtLeast(0L)

data class RemoteSync(val syncedAt: String?, val arrivals: List<Arrival>)

class MessagesRepository(
    private val apiService: ApiService,
    private val cryptoRepository: CryptoRepository,
    private val secureFoldersRepository: SecureFoldersRepository,
    private val channelsRepository: ChannelsRepository,
    private val attachmentIo: AttachmentIo,
    private val messageDao: MessageDao,
    private val listItemDao: ListItemDao,
    private val attachmentDao: AttachmentDao,
    private val queueRepository: SyncQueueRepository,
    private val scheduler: SyncScheduler,
    private val networkMonitor: NetworkMonitor
) {
    private companion object {
        const val UPLOAD_CHUNK_SIZE = 2 * 1024 * 1024
        const val ATTACHMENT_BATCH_SIZE = 20
        private const val ARRIVAL_MAX_AGE_MS = 24L * 60 * 60 * 1000
        // Estados em que a sessão de upload do servidor não aceita mais chunks:
        // não dá para retomar, é preciso recriar a sessão do zero.
        val TERMINAL_UPLOAD_STATUSES = setOf("failed", "cancelled", "expired")
    }

    fun observeMessages(folderId: String): Flow<List<Message>> {
        return messageDao.observeByFolderWithChildren(folderId).mapLatest { rows ->
            val secure = channelsRepository.isSecure(folderId)
            if (secure && !secureFoldersRepository.state.value.unlocked) emptyList()
            else rows.mapNotNull { if (secure) it.toSecureUiOrNull() else it.toUiOrNull() }
        }
    }

    fun observeAllMessages(): Flow<List<Message>> {
        return messageDao.observeActiveWithChildren().mapLatest { rows ->
            rows.mapNotNull { row ->
                val secure = channelsRepository.isSecure(row.message.folderLocalId)
                if (secure && !secureFoldersRepository.state.value.unlocked) {
                    null
                } else if (secure) {
                    row.toSecureUiOrNull()
                } else {
                    row.toUiOrNull()
                }
            }
        }
    }

    private fun MessageEntityWithChildren.toUiOrNull(): Message? {
        val activeListItems = listItems.filter { it.deletedAt == null }
        val activeAttachments = attachments.filter { it.deletedAt == null }
        val itemsClean = activeListItems.filter { !cryptoRepository.looksLikeEnvelope(it.text) }
        val attachmentsClean = activeAttachments.filter { !cryptoRepository.looksLikeEnvelope(it.fileName) }
        val contentEnvelope = cryptoRepository.looksLikeEnvelope(message.content)
        if (contentEnvelope) {
            if (attachmentsClean.isEmpty() && itemsClean.isEmpty()) return null
            return message.copy(content = "").toUi(
                itemsClean.sortedBy { it.position }.map { it.toUi() },
                attachmentsClean.map { it.toUi() }
            )
        }
        return message.toUi(
            itemsClean.sortedBy { it.position }.map { it.toUi() },
            attachmentsClean.map { it.toUi() }
        )
    }

    private fun MessageEntityWithChildren.toSecureUiOrNull(): Message? {
        val activeListItems = listItems.filter { it.deletedAt == null }
        val activeAttachments = attachments.filter { it.deletedAt == null }
        val decryptedContent = secureFoldersRepository.tryDecryptStringOrNull(message.content)
        val itemsDecrypted = activeListItems.mapNotNull { item ->
            val text = secureFoldersRepository.tryDecryptStringOrNull(item.text) ?: return@mapNotNull null
            item.copy(text = text).toUi()
        }
        val attachmentsDecrypted = activeAttachments.mapNotNull { att ->
            val name = secureFoldersRepository.tryDecryptStringOrNull(att.fileName) ?: return@mapNotNull null
            att.copy(fileName = name).toUi()
        }
        if (decryptedContent == null && itemsDecrypted.isEmpty() && attachmentsDecrypted.isEmpty()) return null
        return message.copy(content = decryptedContent ?: "").toUi(
            itemsDecrypted.sortedBy { it.position },
            attachmentsDecrypted
        )
    }

    suspend fun getMessages(folderId: String): List<Message> {
        val secure = channelsRepository.isSecure(folderId)
        if (secure && !secureFoldersRepository.state.value.unlocked) return emptyList()
        return messageDao.byFolder(folderId).map { message ->
            if (secure) message.toSecureUi() else message.toUi(
                listItemDao.byMessage(message.localId).map { it.toUi() },
                attachmentDao.byMessage(message.localId).map { it.toUi() }
            )
        }
    }

    suspend fun search(query: String): List<SearchResult> {
        val term = query.trim()
        if (term.length < 2) return emptyList()
        val channels = channelsRepository.getChannels()
        val hiddenIds = hiddenFolderIds(channels)
        return channels.filter { it.id !in hiddenIds }.flatMap { channel ->
            getMessages(channel.id).mapNotNull { message ->
                if (message.content.contains(term, ignoreCase = true) || channel.name.contains(term, ignoreCase = true)) {
                    SearchResult(channel, message)
                } else {
                    null
                }
            }
        }.sortedByDescending { it.message.createdAt }
    }

    suspend fun sendText(folderId: String, content: String): Message {
        return send(folderId, content, emptyList())
    }

    suspend fun send(folderId: String, content: String, attachments: List<PendingAttachment>): Message {
        val trimmed = content.trim()
        require(trimmed.isNotBlank() || attachments.isNotEmpty()) { "Mensagem vazia" }
        attachments.forEach { AttachmentIo.validateFileSize(it.fileName, it.size) }
        requireFolderAccessible(folderId)
        if (attachments.size <= ATTACHMENT_BATCH_SIZE) {
            return createSingleMessage(folderId, trimmed, attachments)
        }
        val batches = attachments.chunked(ATTACHMENT_BATCH_SIZE)
        var first: Message? = null
        batches.forEachIndexed { index, batch ->
            val batchContent = if (index == 0) trimmed else ""
            val msg = createSingleMessage(folderId, batchContent, batch)
            if (index == 0) first = msg
        }
        return first!!
    }

    private suspend fun createSingleMessage(folderId: String, content: String, attachments: List<PendingAttachment>): Message {
        val secure = channelsRepository.isSecure(folderId)
        val now = nowMs()
        val localId = UUID.randomUUID().toString()
        val type = when {
            attachments.isEmpty() -> "text"
            attachments.any { it.isImage } && attachments.any { !it.isImage } -> "mixed"
            attachments.all { it.isImage } -> "image"
            else -> "document"
        }
        val message = MessageEntity(localId, null, folderId, type, encryptForLocal(content, secure), false, LocalSyncStatus.PendingCreate, null, now, now, null)
        messageDao.upsert(message)
        attachments.forEach { persistAttachment(localId, it, secure) }
        queueRepository.enqueue(
            opType = "create",
            entity = "message",
            entityLocalId = localId,
            parentLocalId = folderId,
            payload = "{\"type\":\"$type\",\"hasAttachments\":${attachments.isNotEmpty()}}",
            dependsOnId = queueRepository.lastPendingOpId(folderId)
        )
        scheduler.scheduleNow()
        return if (secure) message.toSecureUi() else message.toUi(emptyList(), attachmentDao.byMessage(localId).map { it.toUi() })
    }

    suspend fun createChecklist(folderId: String, title: String, items: List<String>): Message {
        val filled = items.map { it.trim() }.filter { it.isNotBlank() }
        require(filled.isNotEmpty()) { "Adicione ao menos um item" }
        requireFolderAccessible(folderId)
        val secure = channelsRepository.isSecure(folderId)
        val now = nowMs()
        val localId = UUID.randomUUID().toString()
        val message = MessageEntity(localId, null, folderId, "list", encryptForLocal(title.trim(), secure), false, LocalSyncStatus.PendingCreate, null, now, now, null)
        messageDao.upsert(message)
        filled.forEachIndexed { index, text ->
            listItemDao.upsert(
                ListItemEntity(
                    localId = UUID.randomUUID().toString(),
                    remoteId = null,
                    messageLocalId = localId,
                    text = encryptForLocal(text, secure),
                    isChecked = false,
                    position = (index + 1).toDouble(),
                    syncStatus = LocalSyncStatus.Synced,
                    lastError = null,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null
                )
            )
        }
        queueRepository.enqueue(
            opType = "create",
            entity = "message",
            entityLocalId = localId,
            parentLocalId = folderId,
            payload = "{\"type\":\"list\"}",
            dependsOnId = queueRepository.lastPendingOpId(folderId)
        )
        scheduler.scheduleNow()
        return if (secure) message.toSecureUi() else message.toUi(listItemDao.byMessage(localId).map { it.toUi() }, emptyList())
    }

    suspend fun deleteMessage(id: String) {
        val row = messageDao.byLocalId(id) ?: return
        val now = nowMs()
        messageDao.update(row.copy(syncStatus = LocalSyncStatus.PendingDelete, updatedAt = now, deletedAt = now))
        queueRepository.enqueue(opType = "delete", entity = "message", entityLocalId = id, parentLocalId = row.folderLocalId)
        scheduler.scheduleNow()
    }

    suspend fun toggleFavorite(id: String): Message? {
        val row = messageDao.byLocalId(id) ?: return null
        requireFolderAccessible(row.folderLocalId)
        val now = nowMs()
        val updated = row.copy(isFavorite = !row.isFavorite, syncStatus = LocalSyncStatus.PendingUpdate, updatedAt = now, lastError = null)
        messageDao.update(updated)
        queueRepository.enqueue(opType = "favorite", entity = "message", entityLocalId = id, parentLocalId = row.folderLocalId, dependsOnId = queueRepository.lastPendingOpId(id))
        scheduler.scheduleNow()
        return if (channelsRepository.isSecure(row.folderLocalId)) updated.toSecureUi() else updated.toUi(listItemDao.byMessage(id).map { it.toUi() }, attachmentDao.byMessage(id).map { it.toUi() })
    }

    suspend fun deleteAttachment(attachmentLocalId: String) {
        val attachment = attachmentDao.byLocalId(attachmentLocalId) ?: return
        val message = messageDao.byLocalId(attachment.messageLocalId) ?: return
        val now = nowMs()
        attachmentDao.update(attachment.copy(
            syncStatus = LocalSyncStatus.PendingDelete,
            updatedAt = now,
            deletedAt = now
        ))
        queueRepository.enqueue(
            opType = "delete",
            entity = "attachment",
            entityLocalId = attachmentLocalId,
            parentLocalId = attachment.messageLocalId,
            dependsOnId = queueRepository.lastPendingOpId(attachmentLocalId)
        )
        cleanupParentMessageIfEmpty(message.localId, excludeAttachmentLocalId = attachmentLocalId)
        scheduler.scheduleNow()
    }

    suspend fun bulkDeleteAttachments(ids: List<String>) {
        ids.forEach { deleteAttachment(it) }
    }

    suspend fun moveAttachment(attachmentLocalId: String, targetFolderLocalId: String) {
        val attachment = attachmentDao.byLocalId(attachmentLocalId) ?: return
        val originalMessage = messageDao.byLocalId(attachment.messageLocalId) ?: return
        requireFolderAccessible(originalMessage.folderLocalId)
        requireFolderAccessible(targetFolderLocalId)
        require(channelsRepository.isSecure(originalMessage.folderLocalId) == channelsRepository.isSecure(targetFolderLocalId)) {
            "Mover entre áreas normal e segura ainda não é suportado."
        }
        val now = nowMs()
        val newMessage = createDetachedMessage(targetFolderLocalId, originalMessage, attachment, favorite = false)
        attachmentDao.update(attachment.copy(
            messageLocalId = newMessage.localId,
            syncStatus = LocalSyncStatus.PendingUpdate,
            updatedAt = now,
            lastError = null
        ))
        queueRepository.enqueue(
            opType = "move",
            entity = "attachment",
            entityLocalId = attachmentLocalId,
            parentLocalId = targetFolderLocalId,
            dependsOnId = queueRepository.lastPendingOpId(attachmentLocalId)
        )
        cleanupParentMessageIfEmpty(originalMessage.localId, excludeAttachmentLocalId = attachmentLocalId)
        scheduler.scheduleNow()
    }

    suspend fun bulkMoveAttachments(ids: List<String>, targetFolderLocalId: String) {
        if (ids.isEmpty()) return
        val attachments = ids.mapNotNull { attachmentDao.byLocalId(it) }
        if (attachments.isEmpty()) return
        requireFolderAccessible(targetFolderLocalId)
        attachments.forEach { att ->
            val src = messageDao.byLocalId(att.messageLocalId) ?: return@forEach
            requireFolderAccessible(src.folderLocalId)
            require(channelsRepository.isSecure(src.folderLocalId) == channelsRepository.isSecure(targetFolderLocalId)) {
                "Mover entre áreas normal e segura ainda não é suportado."
            }
        }
        val now = nowMs()
        val sourceMessageIds = attachments.map { it.messageLocalId }.toSet()
        val firstSource = messageDao.byLocalId(attachments.first().messageLocalId) ?: return
        val newMessage = createDetachedMessage(targetFolderLocalId, firstSource, attachments.first(), favorite = false)
        attachments.forEach { att ->
            attachmentDao.update(att.copy(
                messageLocalId = newMessage.localId,
                syncStatus = LocalSyncStatus.PendingUpdate,
                updatedAt = now,
                lastError = null
            ))
        }
        queueRepository.enqueue(
            opType = "bulkMove",
            entity = "attachment",
            entityLocalId = newMessage.localId,
            parentLocalId = targetFolderLocalId,
            payload = attachments.joinToString(",") { it.localId }
        )
        sourceMessageIds.forEach { srcId -> cleanupParentMessageIfEmpty(srcId, excludeAttachmentLocalId = null) }
        scheduler.scheduleNow()
    }

    suspend fun pushAttachmentBulkMove(newMessageLocalId: String, payload: String) {
        val attachmentLocalIds = payload.split(',').filter { it.isNotBlank() }
        if (attachmentLocalIds.isEmpty()) return
        val attachments = attachmentLocalIds.mapNotNull { attachmentDao.byLocalId(it) }
        val remoteIds = attachments.mapNotNull { it.remoteId }
        if (remoteIds.size != attachments.size) throw IllegalStateException("Anexo ainda sem remoteId")
        val newMessage = messageDao.byLocalId(newMessageLocalId) ?: return
        val targetRemoteId = channelsRepository.getRemoteId(newMessage.folderLocalId)
            ?: throw IllegalStateException("Pasta destino ainda sem remoteId")
        val response = apiService.bulkMoveAttachments(BulkMoveAttachmentsRequest(remoteIds, targetRemoteId)).requireBody()
        val newRemoteMessageId = response.messageId
        if (newRemoteMessageId != null && newMessage.remoteId == null) {
            messageDao.update(newMessage.copy(
                remoteId = newRemoteMessageId,
                syncStatus = LocalSyncStatus.Synced,
                updatedAt = nowMs(),
                lastError = null
            ))
        }
        attachments.forEach {
            attachmentDao.update(it.copy(syncStatus = LocalSyncStatus.Synced, updatedAt = nowMs(), lastError = null))
        }
    }

    suspend fun favoriteAttachment(attachmentLocalId: String) {
        val attachment = attachmentDao.byLocalId(attachmentLocalId) ?: return
        val originalMessage = messageDao.byLocalId(attachment.messageLocalId) ?: return
        val siblings = attachmentDao.byMessage(originalMessage.localId).filter { it.localId != attachmentLocalId }
        if (siblings.isEmpty()) {
            toggleFavorite(originalMessage.localId)
            return
        }
        requireFolderAccessible(originalMessage.folderLocalId)
        val now = nowMs()
        val newMessage = createDetachedMessage(originalMessage.folderLocalId, originalMessage, attachment, favorite = true)
        attachmentDao.update(attachment.copy(
            messageLocalId = newMessage.localId,
            syncStatus = LocalSyncStatus.PendingUpdate,
            updatedAt = now,
            lastError = null
        ))
        queueRepository.enqueue(
            opType = "favorite",
            entity = "attachment",
            entityLocalId = attachmentLocalId,
            parentLocalId = originalMessage.folderLocalId,
            dependsOnId = queueRepository.lastPendingOpId(attachmentLocalId)
        )
        scheduler.scheduleNow()
    }

    private suspend fun createDetachedMessage(
        folderLocalId: String,
        original: MessageEntity,
        attachment: AttachmentEntity,
        favorite: Boolean
    ): MessageEntity {
        val now = nowMs()
        val type = when {
            attachment.fileKind == "image" -> "image"
            else -> "document"
        }
        val newMessage = MessageEntity(
            localId = UUID.randomUUID().toString(),
            remoteId = null,
            folderLocalId = folderLocalId,
            type = type,
            content = "",
            isFavorite = favorite,
            syncStatus = LocalSyncStatus.PendingUpdate,
            lastError = null,
            createdAt = now,
            updatedAt = now,
            deletedAt = null
        )
        messageDao.upsert(newMessage)
        return newMessage
    }

    private suspend fun cleanupParentMessageIfEmpty(messageLocalId: String, excludeAttachmentLocalId: String?) {
        val message = messageDao.byLocalId(messageLocalId) ?: return
        val remaining = attachmentDao.byMessage(messageLocalId).filter { it.localId != excludeAttachmentLocalId }
        val secure = channelsRepository.isSecure(message.folderLocalId)
        val plainContent = if (secure) {
            secureFoldersRepository.tryDecryptStringOrNull(message.content).orEmpty()
        } else {
            cryptoRepository.tryDecryptString(message.content)
        }
        if (remaining.isEmpty() && plainContent.isBlank()) {
            val now = nowMs()
            messageDao.update(message.copy(
                syncStatus = LocalSyncStatus.PendingDelete,
                updatedAt = now,
                deletedAt = now
            ))
        }
    }

    suspend fun pushAttachmentDelete(localId: String) {
        val attachment = attachmentDao.byLocalId(localId) ?: return
        val remoteId = attachment.remoteId
        if (remoteId != null) {
            apiService.deleteAttachment(remoteId).requireSuccess()
        }
        attachmentDao.delete(localId)
    }

    suspend fun pushAttachmentMove(localId: String) {
        val attachment = attachmentDao.byLocalId(localId) ?: return
        val remoteId = attachment.remoteId ?: throw IllegalStateException("Anexo ainda sem remoteId")
        val newMessage = messageDao.byLocalId(attachment.messageLocalId) ?: throw IllegalStateException("Mensagem destino ausente")
        val targetFolderRemoteId = channelsRepository.getRemoteId(newMessage.folderLocalId)
            ?: throw IllegalStateException("Pasta destino ainda sem remoteId")
        val response = apiService.moveAttachment(remoteId, MoveAttachmentRequest(targetFolderRemoteId)).requireBody()
        applyAttachmentMutation(localId, response)
    }

    suspend fun pushAttachmentFavorite(localId: String) {
        val attachment = attachmentDao.byLocalId(localId) ?: return
        val remoteId = attachment.remoteId ?: throw IllegalStateException("Anexo ainda sem remoteId")
        val response = apiService.favoriteAttachment(remoteId).requireBody()
        applyAttachmentMutation(localId, response)
    }

    private suspend fun applyAttachmentMutation(attachmentLocalId: String, response: AttachmentMutationResponse) {
        val attachment = attachmentDao.byLocalId(attachmentLocalId) ?: return
        val newMessage = messageDao.byLocalId(attachment.messageLocalId) ?: return
        val newRemoteMessageId = response.messageId
        if (newRemoteMessageId != null && newMessage.remoteId == null) {
            messageDao.update(newMessage.copy(
                remoteId = newRemoteMessageId,
                isFavorite = (response.isFavorite as? Boolean) ?: newMessage.isFavorite,
                syncStatus = LocalSyncStatus.Synced,
                updatedAt = nowMs(),
                lastError = null
            ))
        }
        attachmentDao.update(attachment.copy(
            syncStatus = LocalSyncStatus.Synced,
            updatedAt = nowMs(),
            lastError = null
        ))
    }

    suspend fun renameAttachment(attachmentLocalId: String, newName: String): Boolean {
        val attachment = attachmentDao.byLocalId(attachmentLocalId) ?: return false
        val message = messageDao.byLocalId(attachment.messageLocalId) ?: return false
        val trimmed = newName.trim()
        require(trimmed.isNotBlank()) { "Nome vazio" }
        requireFolderAccessible(message.folderLocalId)
        val secure = channelsRepository.isSecure(message.folderLocalId)
        val now = nowMs()
        attachmentDao.update(attachment.copy(
            fileName = encryptForLocal(trimmed, secure),
            syncStatus = LocalSyncStatus.PendingUpdate,
            updatedAt = now,
            lastError = null
        ))
        queueRepository.enqueue(
            opType = "rename",
            entity = "attachment",
            entityLocalId = attachmentLocalId,
            parentLocalId = attachment.messageLocalId,
            dependsOnId = queueRepository.lastPendingOpId(attachmentLocalId)
        )
        scheduler.scheduleNow()
        return true
    }

    suspend fun pushAttachmentRename(localId: String) {
        val attachment = attachmentDao.byLocalId(localId) ?: return
        val remoteId = attachment.remoteId ?: throw IllegalStateException("Anexo ainda sem remoteId")
        val message = messageDao.byLocalId(attachment.messageLocalId) ?: throw IllegalStateException("Mensagem ausente")
        val secure = channelsRepository.isSecure(message.folderLocalId)
        val remoteName = remoteString(attachment.fileName, secure)
        apiService.renameAttachment(remoteId, RenameAttachmentRequest(remoteName)).requireBody()
        attachmentDao.byLocalId(localId)?.let {
            attachmentDao.update(it.copy(syncStatus = LocalSyncStatus.Synced, lastError = null, updatedAt = nowMs()))
        }
    }

    suspend fun moveMessage(id: String, targetFolderId: String): Message? {
        val row = messageDao.byLocalId(id) ?: return null
        requireFolderAccessible(row.folderLocalId)
        requireFolderAccessible(targetFolderId)
        require(channelsRepository.isSecure(row.folderLocalId) == channelsRepository.isSecure(targetFolderId)) {
            "Mover entre áreas normal e segura ainda não é suportado."
        }
        val now = nowMs()
        val updated = row.copy(folderLocalId = targetFolderId, syncStatus = LocalSyncStatus.PendingUpdate, updatedAt = now, lastError = null)
        messageDao.update(updated)
        queueRepository.enqueue(opType = "move", entity = "message", entityLocalId = id, parentLocalId = targetFolderId, dependsOnId = queueRepository.lastPendingOpId(id))
        scheduler.scheduleNow()
        return if (channelsRepository.isSecure(targetFolderId)) updated.toSecureUi() else updated.toUi(listItemDao.byMessage(id).map { it.toUi() }, attachmentDao.byMessage(id).map { it.toUi() })
    }

    suspend fun addListItem(messageId: String, text: String) {
        val trimmed = text.trim()
        require(trimmed.isNotBlank()) { "Item vazio" }
        val now = nowMs()
        val itemId = UUID.randomUUID().toString()
        val secure = messageDao.byLocalId(messageId)?.let { channelsRepository.isSecure(it.folderLocalId) } == true
        listItemDao.upsert(ListItemEntity(itemId, null, messageId, encryptForLocal(trimmed, secure), false, now.toDouble(), LocalSyncStatus.PendingCreate, null, now, now, null))
        queueRepository.enqueue("create", "listItem", itemId, messageId, dependsOnId = queueRepository.lastPendingOpId(messageId))
        scheduler.scheduleNow()
    }

    suspend fun updateListItem(messageId: String, itemId: String, text: String? = null, isChecked: Boolean? = null) {
        val row = listItemDao.byLocalId(itemId) ?: return
        val now = nowMs()
        val secure = messageDao.byLocalId(messageId)?.let { channelsRepository.isSecure(it.folderLocalId) } == true
        val nextText = text?.trim()?.takeIf { it.isNotBlank() }?.let { encryptForLocal(it, secure) } ?: row.text
        listItemDao.update(row.copy(text = nextText, isChecked = isChecked ?: row.isChecked, syncStatus = LocalSyncStatus.PendingUpdate, updatedAt = now, lastError = null))
        queueRepository.enqueue("update", "listItem", itemId, messageId, dependsOnId = queueRepository.lastPendingOpId(itemId))
        scheduler.scheduleNow()
    }

    suspend fun toggleListItem(messageId: String, itemId: String) {
        val row = listItemDao.byLocalId(itemId) ?: return
        updateListItem(messageId, itemId, isChecked = !row.isChecked)
    }

    suspend fun deleteListItem(messageId: String, itemId: String) {
        val row = listItemDao.byLocalId(itemId) ?: return
        val now = nowMs()
        listItemDao.update(row.copy(syncStatus = LocalSyncStatus.PendingDelete, updatedAt = now, deletedAt = now))
        queueRepository.enqueue("delete", "listItem", itemId, messageId, dependsOnId = queueRepository.lastPendingOpId(itemId))
        scheduler.scheduleNow()
    }

    suspend fun reorderListItems(messageId: String, orderedIds: List<String>) {
        val now = nowMs()
        orderedIds.forEachIndexed { index, id ->
            listItemDao.byLocalId(id)?.let { listItemDao.update(it.copy(position = ((index + 1) * 1000).toDouble(), syncStatus = LocalSyncStatus.PendingUpdate, updatedAt = now)) }
        }
        queueRepository.enqueue("reorder", "message", messageId, dependsOnId = queueRepository.lastPendingOpId(messageId))
        scheduler.scheduleNow()
    }

    suspend fun downloadAttachment(attachment: Attachment, onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }): File {
        val entity = attachmentDao.byLocalId(attachment.id) ?: throw IllegalStateException("Anexo não encontrado")
        val secure = messageDao.byLocalId(entity.messageLocalId)?.let { channelsRepository.isSecure(it.folderLocalId) } == true
        if (secure) {
            entity.previewLocalPath?.let { File(it) }?.takeIf { it.exists() }?.let { return it }
        }
        attachment.localPath?.let {
            val file = File(it.removePrefix("file://"))
            if (file.exists()) {
                return if (secure) {
                    val previewFile = attachmentIo.cacheFile(attachment.fileName)
                    runCatching { decryptFileStream(entity.messageLocalId, file, previewFile) }.getOrElse {
                        if (!file.looksLikePlainFile(attachment)) throw it
                        file.copyTo(previewFile, overwrite = true)
                    }
                    if (entity.previewLocalPath != previewFile.absolutePath) {
                        attachmentDao.update(entity.copy(previewLocalPath = previewFile.absolutePath, updatedAt = nowMs()))
                    }
                    previewFile
                } else {
                    file
                }
            }
        }
        if (!networkMonitor.isOnline()) throw IllegalStateException("Arquivo indisponível offline. Baixe quando houver conexão.")
        attachmentDao.update(entity.copy(syncStatus = LocalSyncStatus.Downloading, lastError = null))
        val encTmp = attachmentIo.downloadTempFile(entity.localId)
        return runCatching {
            // Baixa o arquivo criptografado em streaming para o disco (sem carregar tudo na
            // RAM) reportando o progresso, depois descriptografa também em streaming.
            streamEncryptedDownload(normalizeDownloadUrl(entity.remoteUrl.orEmpty()), encTmp, onProgress)
            val localFile: File
            val previewFile: File
            if (secure) {
                localFile = attachmentIo.attachmentFile(entity.localId, entity.extension.orEmpty())
                encTmp.copyTo(localFile, overwrite = true)
                previewFile = attachmentIo.cacheFile(attachment.fileName)
                decryptFileStream(entity.messageLocalId, encTmp, previewFile)
            } else {
                localFile = attachmentIo.downloadedFile(entity.localId, entity.fileName)
                decryptFileStream(entity.messageLocalId, encTmp, localFile)
                previewFile = localFile
            }
            attachmentDao.update(entity.copy(
                localPath = localFile.absolutePath,
                previewLocalPath = if (secure) previewFile.absolutePath else entity.previewLocalPath,
                syncStatus = LocalSyncStatus.Synced,
                lastError = null,
                updatedAt = nowMs()
            ))
            previewFile
        }.also { runCatching { encTmp.delete() } }.getOrElse {
            attachmentDao.update(entity.copy(syncStatus = LocalSyncStatus.Failed, lastError = it.message))
            throw it
        }
    }

    private suspend fun streamEncryptedDownload(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        val body = apiService.download(url)
        val total = body.contentLength()
        onProgress(0L, total)
        target.parentFile?.mkdirs()
        body.byteStream().use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    downloaded += n
                    onProgress(downloaded, total)
                }
            }
        }
    }

    private suspend fun decryptFileStream(messageLocalId: String, input: File, output: File) {
        val message = messageDao.byLocalId(messageLocalId)
        val secure = message != null && channelsRepository.isSecure(message.folderLocalId)
        if (secure) {
            val key = secureFoldersRepository.secureKey() ?: throw IllegalStateException("Pastas seguras bloqueadas.")
            cryptoRepository.decryptFileToFileWithKey(input, output, key)
        } else {
            cryptoRepository.decryptFileToFile(input, output)
        }
    }

    suspend fun downloadAttachment(url: String): ByteArray {
        if (!networkMonitor.isOnline()) throw IllegalStateException("Arquivo indisponível offline. Baixe quando houver conexão.")
        return cryptoRepository.decryptBytesFromFile(apiService.download(normalizeDownloadUrl(url)).bytes())
    }

    fun cachePlainFile(fileName: String, bytes: ByteArray): File = attachmentIo.writeCacheFile(fileName, bytes)

    suspend fun retryUpload(messageLocalId: String) {
        attachmentDao.allByMessage(messageLocalId).forEach {
            attachmentDao.update(it.copy(uploadStatus = LocalUploadStatus.Retrying, syncStatus = LocalSyncStatus.Uploading, lastError = null, uploadState = "retomando", updatedAt = nowMs()))
        }
        queueRepository.retryEntity(messageLocalId)
        scheduler.scheduleNow()
    }

    suspend fun cancelUpload(messageLocalId: String) {
        attachmentDao.allByMessage(messageLocalId).forEach { attachment ->
            attachment.uploadId?.let { uploadId -> runCatching { apiService.cancelUpload(uploadId).requireSuccess() } }
            attachmentDao.update(attachment.copy(uploadStatus = LocalUploadStatus.Cancelled, syncStatus = LocalSyncStatus.Failed, lastError = "Upload cancelado", uploadState = "cancelado", updatedAt = nowMs()))
            runCatching { attachmentIo.uploadWorkFile(attachment.localId).delete() }
            if (attachment.remoteId == null) attachment.localPath?.let { path -> runCatching { File(path).delete() } }
        }
        hardDeleteMessage(messageLocalId)
    }

    suspend fun refreshMessagesFromRemote(folderLocalId: String) {
        val folderRemoteId = channelsRepository.getRemoteId(folderLocalId) ?: return
        apiService.messages(folderRemoteId).requireBody().forEach { upsertFromRemote(it, folderLocalId) }
    }

    /**
     * Sincroniza em lote as mensagens de TODAS as pastas numa única paginação por cursor,
     * em vez de uma chamada por pasta (que gerava rajadas de 429 ao entrar num dispositivo
     * novo). Com [since] != null o servidor devolve só o que mudou e também tombstones
     * (deletedAt) para removermos localmente. Retorna o `syncedAt` do servidor a ser
     * guardado como próximo cursor incremental, ou null se nada pôde ser sincronizado.
     */
    suspend fun syncAllFromRemote(since: String?): RemoteSync {
        val arrivals = mutableListOf<Arrival>()
        var cursor: String? = null
        var syncedAt: String? = null
        var refreshedChannels = false
        do {
            val page = apiService.messagesSync(since, cursor).requireBody()
            // Mantemos o syncedAt do início da paginação para não criar buracos caso algo
            // mude entre as páginas (o upsert é idempotente, então reprocessar não dói).
            if (syncedAt == null) syncedAt = page.syncedAt
            page.messages.orEmpty().forEach { remote ->
                if (remote.deletedAt != null) {
                    remote.id?.let { rid -> messageDao.byRemoteId(rid)?.let { hardDeleteMessage(it.localId) } }
                    return@forEach
                }
                var folderLocalId = remote.folderId?.let { channelsRepository.getLocalId(it) }
                if (folderLocalId == null && !refreshedChannels) {
                    // Pasta criada em outro dispositivo agora há pouco: atualiza canais uma vez.
                    channelsRepository.refreshFromRemote()
                    refreshedChannels = true
                    folderLocalId = remote.folderId?.let { channelsRepository.getLocalId(it) }
                }
                if (folderLocalId != null) {
                    val isNew = since != null && remote.id != null && messageDao.byRemoteId(remote.id) == null
                    upsertFromRemote(remote, folderLocalId)
                    if (isNew) arrivalOf(remote, folderLocalId)?.let { arrivals.add(it) }
                }
            }
            cursor = page.nextCursor
        } while (cursor != null)
        return RemoteSync(syncedAt, arrivals)
    }

    private suspend fun arrivalOf(remote: RemoteMessage, folderLocalId: String): Arrival? {
        if (remote.folderIsSecure == true) return null
        if (parseRemoteDate(remote.createdAt) < nowMs() - ARRIVAL_MAX_AGE_MS) return null
        val folder = channelsRepository.getChannel(folderLocalId)?.takeIf { !it.isSecure } ?: return null
        if (channelsRepository.isInHiddenTree(folderLocalId)) return null
        val files = remote.attachments.orEmpty().map { cryptoRepository.tryDecryptString(it.fileName) }
        return Arrival(folderLocalId, folder.name, files, cryptoRepository.tryDecryptString(remote.content))
    }

    suspend fun pushMessageCreate(localId: String) {
        val row = messageDao.byLocalId(localId) ?: return
        val folderRemoteId = channelsRepository.getRemoteId(row.folderLocalId) ?: throw IllegalStateException("Pasta ainda sem remoteId")
        val secure = channelsRepository.isSecure(row.folderLocalId)
        val remote = if (row.type == "list") {
            apiService.createChecklist(
                CreateChecklistRequest(
                    folderId = folderRemoteId,
                    content = row.content.takeIf { it.isNotBlank() }?.let { remoteString(it, secure) } ?: "",
                    items = listItemDao.allByMessage(localId).filter { it.deletedAt == null }.map { ChecklistItemRequest(remoteString(it.text, secure)) }
                )
            ).requireBody()
        } else {
            val atts = attachmentDao.allByMessage(localId).filter { it.deletedAt == null }
            if (atts.isEmpty()) {
                apiService.createMessage(CreateMessageRequest(folderRemoteId, remoteString(row.content, secure))).requireBody()
            } else {
                atts.forEach { attachmentDao.update(it.copy(uploadStatus = LocalUploadStatus.Uploading, syncStatus = LocalSyncStatus.Uploading, lastError = null)) }
                val fields = linkedMapOf<String, RequestBody>()
                fields["folderId"] = textBody(folderRemoteId)
                if (row.content.isNotBlank()) fields["content"] = textBody(remoteString(row.content, secure))
                val uploadIds = atts.mapIndexed { index, attachment ->
                    val upload = prepareUploadFile(attachment, secure)
                    fields["fileMetadata[$index][fileName]"] = textBody(upload.fileNameEnvelope)
                    fields["fileMetadata[$index][mimeType]"] = textBody(attachment.mimeType)
                    fields["fileMetadata[$index][fileKind]"] = textBody(attachment.fileKind ?: "other")
                    fields["fileMetadata[$index][extension]"] = textBody(attachment.extension.orEmpty())
                    fields["fileMetadata[$index][compressed]"] = textBody(if (attachment.compressed == true) "true" else "false")
                    fields["fileMetadata[$index][size]"] = textBody(upload.file.length().toString())
                    val uploadId = uploadAttachmentChunks(attachment, upload)
                    if (!secure) runCatching { upload.file.delete() }
                    fields["uploadIds[$index]"] = textBody(uploadId)
                    uploadId
                }
                require(uploadIds.size == atts.size) { "Falha ao preparar uploads." }
                apiService.uploadMessage(fields, emptyList()).requireBody()
            }
        }
        applyMessageRemote(localId, remote, row.folderLocalId)
    }

    private suspend fun prepareUploadFile(attachment: AttachmentEntity, secure: Boolean): PreparedUpload {
        val localFile = File(attachment.localPath.orEmpty())
        if (!localFile.exists()) throw IllegalStateException("Arquivo local não encontrado.")
        if (secure) {
            return PreparedUpload(localFile, attachment.fileName)
        }

        val workFile = attachmentIo.uploadWorkFile(attachment.localId)
        if (!attachment.uploadId.isNullOrBlank() && workFile.exists() && workFile.length() == localFile.length() + GCM_OVERHEAD_BYTES) {
            return PreparedUpload(workFile, cryptoRepository.encryptString(attachment.fileName))
        }
        val encrypted = cryptoRepository.encryptFileForUpload(localFile, attachment.fileName, workFile)
        return PreparedUpload(encrypted.file, encrypted.fileNameEnvelope, freshlyEncrypted = true)
    }

    private suspend fun uploadAttachmentChunks(attachment: AttachmentEntity, upload: PreparedUpload): String {
        val existingUploadId = attachment.uploadId
        // Tenta retomar a sessão existente; só é válida se ainda existir e não estiver em estado terminal.
        val resumable = if (existingUploadId.isNullOrBlank() || upload.freshlyEncrypted) {
            null
        } else {
            attachmentDao.update(attachment.copy(uploadStatus = LocalUploadStatus.Retrying, uploadState = "retomando", lastError = null))
            runCatching { apiService.uploadStatus(existingUploadId).requireBody() }
                .getOrNull()
                ?.takeUnless { it.status.lowercase() in TERMINAL_UPLOAD_STATUSES }
        }
        val session = resumable ?: run {
            // Sessão inexistente (404/410) ou terminal (failed/cancelled/expired): descarta o
            // uploadId morto e recomeça do zero, evitando o loop de 409 que travava o envio.
            if (!existingUploadId.isNullOrBlank()) {
                if (upload.freshlyEncrypted) runCatching { apiService.cancelUpload(existingUploadId).requireSuccess() }
                attachmentDao.byLocalId(attachment.localId)?.let {
                    attachmentDao.update(it.copy(uploadId = null, nextChunkIndex = 0, uploadedBytes = 0, totalChunks = 0, chunkSize = 0))
                }
            }
            apiService.createUpload(
                CreateUploadRequest(
                    fileName = upload.fileNameEnvelope,
                    mimeType = attachment.mimeType,
                    size = upload.file.length(),
                    chunkSize = UPLOAD_CHUNK_SIZE,
                    extension = attachment.extension.orEmpty(),
                    fileKind = attachment.fileKind ?: "other",
                    compressed = attachment.compressed == true
                )
            ).requireBody()
        }

        var uploadId = session.uploadId
        var chunkSize = session.chunkSize
        var nextChunkIndex = session.nextChunkIndex
        var uploadedBytes = session.receivedBytes
        var totalChunks = session.totalChunks
        attachmentDao.update(
            attachment.copy(
                uploadId = uploadId,
                chunkSize = chunkSize,
                totalChunks = totalChunks,
                nextChunkIndex = nextChunkIndex,
                uploadedBytes = uploadedBytes,
                uploadStatus = LocalUploadStatus.Uploading,
                uploadState = "enviando",
                lastError = null,
                updatedAt = nowMs()
            )
        )

        while (nextChunkIndex < totalChunks) {
            val offset = nextChunkIndex.toLong() * chunkSize.toLong()
            val length = min(chunkSize.toLong(), upload.file.length() - offset)
            val fields = linkedMapOf<String, RequestBody>()
            fields["chunkIndex"] = textBody(nextChunkIndex.toString())
            fields["totalChunks"] = textBody(totalChunks.toString())
            fields["chunkSize"] = textBody(chunkSize.toString())
            val part = MultipartBody.Part.createFormData(
                "chunk",
                "chunk-$nextChunkIndex.bin",
                FileChunkRequestBody(upload.file, offset, length)
            )
            val response = apiService.uploadChunk(uploadId, fields, part).requireBody()
            chunkSize = response.chunkSize
            totalChunks = response.totalChunks
            nextChunkIndex = response.nextChunkIndex
            uploadedBytes = response.receivedBytes
            attachmentDao.byLocalId(attachment.localId)?.let {
                attachmentDao.update(
                    it.copy(
                        chunkSize = chunkSize,
                        totalChunks = totalChunks,
                        nextChunkIndex = nextChunkIndex,
                        uploadedBytes = uploadedBytes,
                        uploadStatus = LocalUploadStatus.Uploading,
                        uploadState = "enviando",
                        updatedAt = nowMs()
                    )
                )
            }
        }

        val completed = apiService.completeUpload(uploadId).requireBody()
        attachmentDao.byLocalId(attachment.localId)?.let {
            attachmentDao.update(
                it.copy(
                    chunkSize = completed.chunkSize,
                    totalChunks = completed.totalChunks,
                    nextChunkIndex = completed.nextChunkIndex,
                    uploadedBytes = completed.size,
                    uploadStatus = LocalUploadStatus.Uploading,
                    uploadState = "concluído",
                    updatedAt = nowMs()
                )
            )
        }
        return uploadId
    }

    suspend fun pushMessageDelete(localId: String) {
        val row = messageDao.byLocalId(localId) ?: return
        row.remoteId?.let { apiService.deleteMessage(it).requireSuccess() }
        hardDeleteMessage(localId)
    }

    suspend fun pushMessageFavorite(localId: String) {
        val row = messageDao.byLocalId(localId) ?: return
        val remoteId = row.remoteId ?: throw IllegalStateException("Mensagem ainda sem remoteId")
        applyMessageRemote(localId, apiService.toggleFavorite(remoteId).requireBody(), row.folderLocalId)
    }

    suspend fun pushMessageMove(localId: String) {
        val row = messageDao.byLocalId(localId) ?: return
        val remoteId = row.remoteId ?: throw IllegalStateException("Mensagem ainda sem remoteId")
        val folderRemoteId = channelsRepository.getRemoteId(row.folderLocalId) ?: throw IllegalStateException("Pasta destino ainda sem remoteId")
        applyMessageRemote(localId, apiService.moveMessage(remoteId, MoveMessageRequest(folderRemoteId)).requireBody(), row.folderLocalId)
    }

    suspend fun pushListItem(localId: String, opType: String) {
        val row = listItemDao.byLocalId(localId) ?: return
        val message = messageDao.byLocalId(row.messageLocalId) ?: return
        val messageRemoteId = message.remoteId ?: throw IllegalStateException("Mensagem ainda sem remoteId")
        val secure = channelsRepository.isSecure(message.folderLocalId)
        when (opType) {
            "create" -> applyListItemRemote(localId, apiService.addListItem(messageRemoteId, AddListItemRequest(remoteString(row.text, secure))).requireBody(), secure)
            "update" -> applyListItemRemote(localId, apiService.updateListItem(messageRemoteId, row.remoteId ?: throw IllegalStateException("Item ainda sem remoteId"), UpdateListItemRequest(text = remoteString(row.text, secure), isChecked = row.isChecked)).requireBody(), secure)
            "toggle" -> applyListItemRemote(localId, apiService.toggleListItem(messageRemoteId, row.remoteId ?: throw IllegalStateException("Item ainda sem remoteId")).requireBody(), secure)
            "delete" -> {
                val remoteId = row.remoteId
                if (remoteId != null) apiService.deleteListItem(messageRemoteId, remoteId).requireSuccess()
                listItemDao.delete(localId)
            }
        }
    }

    suspend fun pushReorder(messageLocalId: String) {
        val messageRemoteId = messageDao.byLocalId(messageLocalId)?.remoteId ?: throw IllegalStateException("Mensagem ainda sem remoteId")
        val remoteIds = listItemDao.byMessage(messageLocalId).sortedBy { it.position }.map { it.remoteId ?: throw IllegalStateException("Algum item ainda sem remoteId") }
        apiService.reorderListItems(messageRemoteId, ReorderListItemsRequest(remoteIds)).requireSuccess()
        val now = nowMs()
        listItemDao.byMessage(messageLocalId).forEach { listItemDao.update(it.copy(syncStatus = LocalSyncStatus.Synced, lastError = null, updatedAt = now)) }
    }

    suspend fun markFailed(entity: String, localId: String, error: String) {
        when (entity) {
            "message" -> messageDao.byLocalId(localId)?.let {
                messageDao.update(it.copy(syncStatus = LocalSyncStatus.Failed, lastError = error))
                attachmentDao.allByMessage(localId).forEach { attachment ->
                    attachmentDao.update(attachment.copy(syncStatus = LocalSyncStatus.Failed, uploadStatus = LocalUploadStatus.Failed, lastError = error))
                }
            }
            "listItem" -> listItemDao.byLocalId(localId)?.let { listItemDao.update(it.copy(syncStatus = LocalSyncStatus.Failed, lastError = error)) }
            "attachment" -> attachmentDao.byLocalId(localId)?.let { attachmentDao.update(it.copy(syncStatus = LocalSyncStatus.Failed, uploadStatus = LocalUploadStatus.Failed, lastError = error)) }
        }
    }

    private suspend fun persistAttachment(messageLocalId: String, attachment: PendingAttachment, secure: Boolean) {
        val now = nowMs()
        val localId = UUID.randomUUID().toString()
        val file = if (secure) {
            val key = secureFoldersRepository.secureKey() ?: throw IllegalStateException("Pastas seguras bloqueadas.")
            val source = attachmentIo.persistAttachment(localId, attachment)
            val encrypted = cryptoRepository.encryptFileForUploadWithKey(
                source,
                key,
                secureFoldersRepository.encryptString(attachment.fileName),
                attachmentIo.temporaryWorkFile(localId)
            )
            encrypted.file.copyTo(source, overwrite = true)
            runCatching { encrypted.file.delete() }
            source
        } else {
            attachmentIo.persistAttachment(localId, attachment)
        }
        attachmentDao.upsert(
            AttachmentEntity(
                localId = localId,
                remoteId = null,
                messageLocalId = messageLocalId,
                fileName = encryptForLocal(attachment.fileName, secure),
                mimeType = attachment.mimeType,
                size = file.length().let { if (secure) plainSize(it) else it }.takeIf { it > 0L } ?: attachment.size,
                fileKind = attachment.kind.toRemoteKind(),
                extension = attachment.extension,
                compressed = attachment.compress && attachment.isImage,
                localPath = file.absolutePath,
                remoteUrl = null,
                previewLocalPath = null,
                previewUrl = null,
                uploadStatus = LocalUploadStatus.PendingUpload,
                syncStatus = LocalSyncStatus.PendingCreate,
                lastError = null,
                createdAt = now,
                updatedAt = now,
                deletedAt = null
            )
        )
    }

    private suspend fun upsertFromRemote(remote: RemoteMessage, folderLocalId: String): String {
        val remoteId = remote.id ?: return ""
        val remoteUpdatedAt = parseRemoteDate(remote.updatedAt)
        val remoteCreatedAt = parseRemoteDate(remote.createdAt)
        val existing = messageDao.byRemoteId(remoteId)
        val localId = existing?.localId ?: UUID.randomUUID().toString()
        val secure = remote.folderIsSecure == true || channelsRepository.isSecure(folderLocalId)
        if (existing == null) {
            messageDao.upsert(MessageEntity(localId, remoteId, folderLocalId, remote.type.toLocalMessageType(), localString(remote.content, secure), remote.isFavorite.asBoolean(), LocalSyncStatus.Synced, null, remoteCreatedAt, remoteUpdatedAt, null))
        } else if (existing.syncStatus == LocalSyncStatus.Synced && (remoteUpdatedAt > existing.updatedAt || (!secure && cryptoRepository.looksLikeEnvelope(existing.content)))) {
            messageDao.update(existing.copy(folderLocalId = folderLocalId, type = remote.type.toLocalMessageType(), content = localString(remote.content, secure), isFavorite = remote.isFavorite.asBoolean(), updatedAt = remoteUpdatedAt, lastError = null))
        }
        remote.listItems.orEmpty().forEach { upsertListItemFromRemote(localId, it, secure) }
        remote.attachments.orEmpty().forEach { upsertAttachmentFromRemote(localId, it, secure) }
        return localId
    }

    private suspend fun upsertListItemFromRemote(messageLocalId: String, remote: RemoteListItem, secure: Boolean) {
        val remoteId = remote.id ?: return
        val existing = listItemDao.byRemoteId(remoteId)
        val updatedAt = parseRemoteDate(remote.updatedAt)
        if (existing == null) {
            listItemDao.upsert(ListItemEntity(UUID.randomUUID().toString(), remoteId, messageLocalId, localString(remote.text, secure), remote.isChecked.asBoolean(), remote.position.asDouble(), LocalSyncStatus.Synced, null, parseRemoteDate(remote.createdAt), updatedAt, null))
        } else if (existing.syncStatus == LocalSyncStatus.Synced && (updatedAt > existing.updatedAt || (!secure && cryptoRepository.looksLikeEnvelope(existing.text)))) {
            listItemDao.update(existing.copy(text = localString(remote.text, secure), isChecked = remote.isChecked.asBoolean(), position = remote.position.asDouble(), updatedAt = updatedAt, lastError = null))
        }
    }

    private suspend fun upsertAttachmentFromRemote(messageLocalId: String, remote: RemoteAttachment, secure: Boolean) {
        val remoteId = remote.id ?: return
        val existing = attachmentDao.byRemoteId(remoteId)
        val now = nowMs()
        if (existing == null) {
            attachmentDao.upsert(
                AttachmentEntity(
                    localId = UUID.randomUUID().toString(),
                    remoteId = remoteId,
                    messageLocalId = messageLocalId,
                    fileName = localString(remote.fileName, secure),
                    mimeType = remote.mimeType ?: "application/octet-stream",
                    size = plainSize(remote.size.asLong()),
                    fileKind = remote.fileKind,
                    extension = remote.extension,
                    compressed = remote.compressed.asBoolean(),
                    localPath = null,
                    remoteUrl = remote.url,
                    previewLocalPath = null,
                    previewUrl = remote.previewUrl,
                    uploadStatus = LocalUploadStatus.Uploaded,
                    uploadedBytes = plainSize(remote.size.asLong()),
                    syncStatus = LocalSyncStatus.Synced,
                    lastError = null,
                    createdAt = parseRemoteDate(remote.createdAt),
                    updatedAt = now,
                    deletedAt = null
                )
            )
        } else if (existing.syncStatus == LocalSyncStatus.Synced) {
            attachmentDao.update(existing.copy(fileName = localString(remote.fileName, secure), mimeType = remote.mimeType ?: existing.mimeType, size = plainSize(remote.size.asLong()), fileKind = remote.fileKind ?: existing.fileKind, extension = remote.extension ?: existing.extension, compressed = remote.compressed.asBoolean(), remoteUrl = remote.url, previewUrl = remote.previewUrl ?: existing.previewUrl, uploadStatus = LocalUploadStatus.Uploaded, uploadedBytes = plainSize(remote.size.asLong()), updatedAt = now, lastError = null))
        }
    }

    private suspend fun applyMessageRemote(localId: String, remote: RemoteMessage, folderLocalId: String) {
        val row = messageDao.byLocalId(localId) ?: return
        val secure = channelsRepository.isSecure(folderLocalId)
        messageDao.update(row.copy(remoteId = remote.id, content = localString(remote.content, secure), isFavorite = remote.isFavorite.asBoolean(), updatedAt = parseRemoteDate(remote.updatedAt), syncStatus = LocalSyncStatus.Synced, lastError = null))
        remote.listItems.orEmpty().forEachIndexed { index, item ->
            val local = listItemDao.allByMessage(localId).getOrNull(index) ?: return@forEachIndexed
            applyListItemRemote(local.localId, item, secure)
        }
        remote.attachments.orEmpty().forEachIndexed { index, attachment ->
            val local = attachmentDao.allByMessage(localId).getOrNull(index) ?: return@forEachIndexed
            attachmentDao.update(local.copy(remoteId = attachment.id, remoteUrl = attachment.url, previewUrl = attachment.previewUrl, uploadStatus = LocalUploadStatus.Uploaded, syncStatus = LocalSyncStatus.Synced, updatedAt = nowMs(), lastError = null))
        }
    }

    private suspend fun applyListItemRemote(localId: String, remote: RemoteListItem, secure: Boolean = false) {
        val row = listItemDao.byLocalId(localId) ?: return
        listItemDao.update(row.copy(remoteId = remote.id, text = localString(remote.text, secure), isChecked = remote.isChecked.asBoolean(), position = remote.position.asDouble(), updatedAt = parseRemoteDate(remote.updatedAt), syncStatus = LocalSyncStatus.Synced, lastError = null))
    }

    private suspend fun requireFolderAccessible(folderId: String) {
        if (channelsRepository.isSecure(folderId) && !secureFoldersRepository.state.value.unlocked) {
            throw IllegalStateException("Pastas seguras bloqueadas.")
        }
    }

    private suspend fun remoteString(value: String, secure: Boolean): String {
        return if (secure) value else cryptoRepository.encryptString(value)
    }

    private suspend fun localString(value: String?, secure: Boolean): String {
        return if (secure) value.orEmpty() else cryptoRepository.tryDecryptString(value)
    }

    private fun encryptForLocal(value: String, secure: Boolean): String {
        return if (secure && value.isNotBlank()) secureFoldersRepository.encryptString(value) else value
    }

    private suspend fun encryptAttachmentBytes(bytes: ByteArray, fileName: String, secure: Boolean): EncryptedFile {
        return if (secure) {
            val key = secureFoldersRepository.secureKey() ?: throw IllegalStateException("Pastas seguras bloqueadas.")
            cryptoRepository.encryptBytesForFileWithKey(bytes, fileName, key, secureFoldersRepository.encryptString(fileName))
        } else {
            cryptoRepository.encryptBytesForFile(bytes, fileName)
        }
    }

    private suspend fun MessageEntity.toSecureUi(): Message {
        return copy(content = secureFoldersRepository.tryDecryptString(content)).toUi(
            listItemDao.byMessage(localId).map { it.copy(text = secureFoldersRepository.tryDecryptString(it.text)).toUi() },
            attachmentDao.byMessage(localId).map { it.copy(fileName = secureFoldersRepository.tryDecryptString(it.fileName)).toUi() }
        )
    }

    private fun MessageEntityWithChildren.toSecureUi(): Message {
        return message.copy(content = secureFoldersRepository.tryDecryptString(message.content)).toUi(
            listItems.filter { it.deletedAt == null }.sortedBy { it.position }.map { it.copy(text = secureFoldersRepository.tryDecryptString(it.text)).toUi() },
            attachments.filter { it.deletedAt == null }.map { it.copy(fileName = secureFoldersRepository.tryDecryptString(it.fileName)).toUi() }
        )
    }

    private suspend fun hardDeleteMessage(localId: String) {
        listItemDao.deleteByMessage(localId)
        attachmentDao.deleteByMessage(localId)
        messageDao.delete(localId)
    }

    private fun textBody(value: String): RequestBody = value.toRequestBody("text/plain".toMediaType())

    private fun normalizeDownloadUrl(url: String): String = url.removePrefix("/api/").removePrefix("api/")
}

private fun File.looksLikePlainFile(attachment: Attachment): Boolean {
    val header = inputStream().use { input -> ByteArray(12).let { it.copyOf(input.read(it).coerceAtLeast(0)) } }
    return header.looksLikePlainHeader(attachment)
}

private fun ByteArray.looksLikePlainHeader(attachment: Attachment): Boolean {
    val ext = attachment.extension.lowercase()
    return when {
        startsWithBytes(0x89, 0x50, 0x4E, 0x47) -> true
        startsWithBytes(0xFF, 0xD8, 0xFF) -> true
        startsWithAscii("GIF87a") || startsWithAscii("GIF89a") -> true
        size >= 12 && startsWithAscii("RIFF") && copyOfRange(8, 12).decodeToString() == "WEBP" -> true
        attachment.kind == FileKind.Text || attachment.mimeType.startsWith("text/") || ext in setOf("txt", "md", "json", "xml", "csv", "log") -> true
        else -> false
    }
}

private fun ByteArray.startsWithBytes(vararg bytes: Int): Boolean {
    return size >= bytes.size && bytes.indices.all { this[it].toInt() and 0xFF == bytes[it] }
}

private fun ByteArray.startsWithAscii(value: String): Boolean {
    return size >= value.length && copyOfRange(0, value.length).decodeToString() == value
}

private fun MessageEntityWithChildren.toUi(): Message {
    return message.toUi(
        listItems.filter { it.deletedAt == null }.sortedBy { it.position }.map { it.toUi() },
        attachments.filter { it.deletedAt == null }.map { it.toUi() }
    )
}

private fun Any?.asBoolean(): Boolean = when (this) {
    is Boolean -> this
    is Number -> toInt() == 1
    is String -> equals("true", ignoreCase = true) || this == "1"
    else -> false
}

private fun Any?.asLong(): Long = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull() ?: 0L
    else -> 0L
}

private fun Any?.asDouble(): Double = when (this) {
    is Number -> toDouble()
    is String -> toDoubleOrNull() ?: 0.0
    else -> 0.0
}

data class SearchResult(
    val channel: Channel,
    val message: Message
)

private data class PreparedUpload(
    val file: File,
    val fileNameEnvelope: String,
    val freshlyEncrypted: Boolean = false
)

private class FileChunkRequestBody(
    private val file: File,
    private val offset: Long,
    private val byteCount: Long
) : RequestBody() {
    override fun contentType() = "application/octet-stream".toMediaType()

    override fun contentLength(): Long = byteCount

    override fun writeTo(sink: BufferedSink) {
        FileInputStream(file).use { input ->
            var skipped = 0L
            while (skipped < offset) {
                val current = input.skip(offset - skipped)
                if (current <= 0L) throw IllegalStateException("Não foi possível posicionar o chunk.")
                skipped += current
            }
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = byteCount
            while (remaining > 0) {
                val read = input.read(buffer, 0, min(buffer.size.toLong(), remaining).toInt())
                if (read < 0) break
                sink.write(buffer, 0, read)
                remaining -= read.toLong()
            }
        }
    }
}
