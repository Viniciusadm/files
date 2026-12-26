package com.archieapps.relay.downloads

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.archieapps.relay.R
import kotlin.concurrent.thread

data class SavedDownload(val uri: Uri, val name: String, val mimeType: String, val place: String)

class DownloadNotifier(private val context: Context) {
    fun notify(files: List<SavedDownload>) {
        if (!isAllowed()) return
        ensureChannel()
        files.forEachIndexed { index, file -> post(file, silent = index > 0) }
    }

    private fun post(file: SavedDownload, silent: Boolean) {
        val id = file.uri.hashCode()
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(file.uri, file.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val send = Intent(Intent.ACTION_SEND)
            .setType(file.mimeType)
            .putExtra(Intent.EXTRA_STREAM, file.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, file.uri)
        val delete = Intent(context, DeleteDownloadReceiver::class.java)
            .setData(file.uri)
            .putExtra(DeleteDownloadReceiver.EXTRA_NOTIFICATION_ID, id)
        val open = chooser(view, "open", id)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(file.name)
            .setContentText("Salvo em ${file.place}")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(silent)
            .addAction(0, "Abrir", open)
            .addAction(0, "Compartilhar", chooser(send, "share", id))
            .addAction(0, "Excluir", PendingIntent.getBroadcast(context, id, delete, FLAGS))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            return
        }
    }

    private fun chooser(target: Intent, kind: String, id: Int): PendingIntent {
        val intent = Intent.createChooser(target, null)
            .setIdentifierCompat("$kind-$id")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, "$kind-$id".hashCode(), intent, FLAGS)
    }

    private fun Intent.setIdentifierCompat(value: String): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setIdentifier(value) else this

    private fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Arquivos baixados", NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "downloads"
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}

class DeleteDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val app = context.applicationContext
        val result = goAsync()
        thread {
            val deleted = runCatching { app.contentResolver.delete(uri, null, null) }.isSuccess
            if (deleted) NotificationManagerCompat.from(app).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(app, if (deleted) "Excluído do celular" else "Não foi possível excluir.", Toast.LENGTH_SHORT).show()
                result.finish()
            }
        }
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "notificationId"
    }
}
