package com.archieapps.relay.sync

import com.archieapps.relay.data.remote.toFriendlyMessage
import com.archieapps.relay.data.local.db.QueueStatus
import com.archieapps.relay.data.local.db.SyncQueueDao
import com.archieapps.relay.data.local.db.SyncQueueEntity
import com.archieapps.relay.data.local.db.SyncStateDao
import com.archieapps.relay.data.local.db.SyncStateEntity
import com.archieapps.relay.data.local.db.nowMs
import com.archieapps.relay.data.repository.ChannelsRepository
import com.archieapps.relay.data.repository.CryptoRepository
import com.archieapps.relay.data.repository.InboxRepository
import com.archieapps.relay.data.repository.MessagesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.min
import kotlin.random.Random

fun isReadyToPush(op: SyncQueueEntity, dependency: SyncQueueEntity?): Boolean =
    op.dependsOnId == null || dependency == null || dependency.status == QueueStatus.Done

class SyncEngine(
    private val cryptoRepository: CryptoRepository,
    private val networkMonitor: NetworkMonitor,
    private val statusStore: SyncStatusStore,
    private val queueDao: SyncQueueDao,
    private val syncStateDao: SyncStateDao,
    private val channelsRepository: ChannelsRepository,
    private val messagesRepository: MessagesRepository,
    private val inboxRepository: InboxRepository,
    private val arrivalNotifier: ArrivalNotifier,
    private val scheduler: SyncScheduler
) {
    private val mutex = Mutex()

    private companion object {
        const val MESSAGES_SYNC_KEY = "messages:all"
        const val MAX_SCHEDULED_ATTEMPTS = 10
        const val MIN_RETRY_DELAY_MS = 1_000L
    }

    init {
        queueDao.observePendingCount().onEach { statusStore.setPending(it) }.launchIn(kotlinx.coroutines.GlobalScope)
        networkMonitor.online.onEach {
            statusStore.setOnline(it)
            if (it) runCatching { runOnce() }
        }.launchIn(kotlinx.coroutines.GlobalScope)
    }

    suspend fun pushPending() = mutex.withLock {
        if (!cryptoRepository.hasKey()) {
            statusStore.setGlobal(GlobalSyncState.WaitingKey)
            return@withLock
        }
        statusStore.setGlobal(GlobalSyncState.Syncing)
        try {
            queueDao.requeueInFlight(nowMs())
            drainQueue()
        } finally {
            statusStore.setGlobal(GlobalSyncState.Idle)
        }
        scheduleNextAttempt()
    }

    suspend fun runOnce() {
        if (!mutex.tryLock()) return
        try {
            if (!cryptoRepository.hasKey()) {
                statusStore.setGlobal(GlobalSyncState.WaitingKey)
                return
            }
            if (!networkMonitor.isOnline()) {
                statusStore.setGlobal(GlobalSyncState.Offline)
                return
            }
            statusStore.setGlobal(GlobalSyncState.Syncing)
            queueDao.requeueInFlight(nowMs())
            drainQueue()
            scheduleNextAttempt()
            channelsRepository.refreshFromRemote()
            syncStateDao.upsert(SyncStateEntity("channels", nowMs(), null))
            if (runCatching { inboxRepository.importPending() }.getOrDefault(0) > 0) {
                drainQueue()
                scheduleNextAttempt()
            }
            // Sync em lote: 1 chamada paginada para todas as pastas (antes era 1 por pasta,
            // o que gerava as rajadas de 429). O cursor incremental fica em "messages:all".
            val since = syncStateDao.byEntity(MESSAGES_SYNC_KEY)?.cursor
            val (syncedAt, arrivals) = messagesRepository.syncAllFromRemote(since)
            if (syncedAt != null) {
                syncStateDao.upsert(SyncStateEntity(MESSAGES_SYNC_KEY, nowMs(), syncedAt))
            }
            arrivalNotifier.notify(arrivals)
            queueDao.cleanupDone()
            statusStore.markSynced()
        } catch (error: Throwable) {
            statusStore.setGlobal(GlobalSyncState.Failed)
            throw error
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun drainQueue() {
        var safetyCounter = 0
        while (safetyCounter++ < 500) {
            val op = nextReadyOp() ?: break
            queueDao.update(op.copy(status = QueueStatus.InFlight))
            runCatching {
                when ("${op.entity}.${op.opType}") {
                    "channel.create" -> channelsRepository.pushCreate(op.entityLocalId)
                    "channel.update" -> channelsRepository.pushUpdate(op.entityLocalId)
                    "channel.delete" -> channelsRepository.pushDelete(op.entityLocalId)
                    "message.create" -> messagesRepository.pushMessageCreate(op.entityLocalId)
                    "message.delete" -> messagesRepository.pushMessageDelete(op.entityLocalId)
                    "message.favorite" -> messagesRepository.pushMessageFavorite(op.entityLocalId)
                    "message.move" -> messagesRepository.pushMessageMove(op.entityLocalId)
                    "message.reorder" -> messagesRepository.pushReorder(op.entityLocalId)
                    "listItem.create" -> messagesRepository.pushListItem(op.entityLocalId, "create")
                    "listItem.update" -> messagesRepository.pushListItem(op.entityLocalId, "update")
                    "listItem.toggle" -> messagesRepository.pushListItem(op.entityLocalId, "toggle")
                    "listItem.delete" -> messagesRepository.pushListItem(op.entityLocalId, "delete")
                    "attachment.rename" -> messagesRepository.pushAttachmentRename(op.entityLocalId)
                    "attachment.delete" -> messagesRepository.pushAttachmentDelete(op.entityLocalId)
                    "attachment.move" -> messagesRepository.pushAttachmentMove(op.entityLocalId)
                    "attachment.favorite" -> messagesRepository.pushAttachmentFavorite(op.entityLocalId)
                    "attachment.bulkMove" -> messagesRepository.pushAttachmentBulkMove(op.entityLocalId, op.payload)
                    else -> throw IllegalStateException("Operação não suportada: ${op.entity}.${op.opType}")
                }
            }.onSuccess {
                queueDao.update(op.copy(status = QueueStatus.Done, lastError = null))
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val attempts = op.attempts + 1
                val message = error.toFriendlyMessage()
                val next = nowMs() + backoff(attempts)
                queueDao.update(op.copy(status = QueueStatus.Queued, attempts = attempts, nextAttemptAt = next, lastError = message))
                when (op.entity) {
                    "channel" -> channelsRepository.markFailed(op.entityLocalId, message)
                    else -> messagesRepository.markFailed(op.entity, op.entityLocalId, message)
                }
                // A operação já foi reagendada com backoff (sai de `ready`); seguimos drenando
                // as demais operações prontas em vez de interromper a fila inteira por um erro.
                continue
            }
        }
    }

    private suspend fun nextReadyOp() = queueDao.ready(nowMs()).firstOrNull { op ->
        isReadyToPush(op, op.dependsOnId?.let { queueDao.byId(it) })
    }

    private suspend fun scheduleNextAttempt() {
        val next = queueDao.nextAttemptAt(MAX_SCHEDULED_ATTEMPTS) ?: return
        scheduler.scheduleRetry((next - nowMs()).coerceAtLeast(MIN_RETRY_DELAY_MS))
    }

    private fun backoff(attempts: Int): Long {
        val base = min((1 shl min(attempts, 10)) * 1000L, 5 * 60 * 1000L)
        return (base * (0.5 + Random.nextDouble() * 0.5)).toLong()
    }
}
