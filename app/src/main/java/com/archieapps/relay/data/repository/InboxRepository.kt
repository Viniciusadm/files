package com.archieapps.relay.data.repository

import android.net.Uri
import com.archieapps.relay.BuildConfig
import com.archieapps.relay.data.remote.ApiService
import com.archieapps.relay.data.remote.CreateApiTokenRequest
import com.archieapps.relay.data.remote.RemoteInboxItem
import com.archieapps.relay.data.remote.requireBody
import com.archieapps.relay.data.remote.requireSuccess
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.model.PendingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VoiceWebhook(val url: String, val token: String)

class InboxRepository(
    private val apiService: ApiService,
    private val channelsRepository: ChannelsRepository,
    private val messagesRepository: MessagesRepository,
    private val attachmentIo: AttachmentIo
) {
    suspend fun createVoiceWebhook(): VoiceWebhook {
        val token = apiService.createApiToken(CreateApiTokenRequest("Gravador de Voz", listOf("voice"))).requireBody()
        val plain = token.plainTextToken ?: throw IllegalStateException("O servidor não devolveu o token.")
        return VoiceWebhook(BuildConfig.API_BASE_URL.trimEnd('/') + "/hooks/voice", plain)
    }

    suspend fun importPending(): Int {
        val items = apiService.inbox().requireBody()
        if (items.isEmpty()) return 0
        val folderId = folder()
        var imported = 0
        for (item in items) {
            runCatching { import(item, folderId) }.onSuccess { imported++ }
        }
        return imported
    }

    private suspend fun import(item: RemoteInboxItem, folderId: String) {
        val fileName = item.fileName?.takeIf { it.isNotBlank() } ?: "${item.name ?: "Gravação"}.m4a"
        val mime = item.mimeType ?: "application/octet-stream"
        val file = attachmentIo.cacheFile(fileName)
        try {
            withContext(Dispatchers.IO) {
                apiService.inboxDownload(item.id).use { body ->
                    body.byteStream().use { input -> file.outputStream().use { input.copyTo(it) } }
                }
            }
            val pending = PendingAttachment(
                uri = Uri.fromFile(file),
                fileName = fileName,
                mimeType = mime,
                size = file.length(),
                kind = if (mime.startsWith("audio/")) FileKind.Audio else FileKind.Other,
                extension = fileName.substringAfterLast('.', "").lowercase(),
                isImage = false
            )
            messagesRepository.send(folderId, item.text.orEmpty(), listOf(pending))
        } finally {
            file.delete()
        }
        apiService.deleteInbox(item.id).requireSuccess()
    }

    private suspend fun folder(): String {
        channelsRepository.getChannels()
            .firstOrNull { it.parentId == null && it.name.equals(FOLDER, ignoreCase = true) }
            ?.let { return it.id }
        return channelsRepository.createChannel(FOLDER, "Inbox", "#8b5cf6").id
    }

    private companion object {
        const val FOLDER = "Gravações"
    }
}
