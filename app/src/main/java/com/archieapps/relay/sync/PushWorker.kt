package com.archieapps.relay.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.archieapps.relay.FlesApp
import com.archieapps.relay.R
import kotlinx.coroutines.CancellationException

class PushWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as FlesApp).container
        if (container.authRepository.getSavedToken().isNullOrBlank()) return Result.success()
        return try {
            container.syncEngine.pushPending()
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            container.syncScheduler.scheduleRetry(RETRY_DELAY_MS)
            Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Envios em andamento", NotificationManager.IMPORTANCE_LOW)
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Enviando")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "uploads"
        const val NOTIFICATION_ID = 7301
        const val RETRY_DELAY_MS = 30_000L
    }
}
