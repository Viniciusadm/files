package com.archieapps.relay.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.archieapps.relay.MainActivity
import com.archieapps.relay.R

data class Arrival(val folderId: String, val folderName: String, val fileNames: List<String>, val text: String)

data class ArrivalSummary(val title: String, val body: String)

fun summarizeArrivals(arrivals: List<Arrival>): ArrivalSummary {
    val folder = arrivals.first().folderName
    val files = arrivals.flatMap { it.fileNames }
    val notes = arrivals.filter { it.fileNames.isEmpty() }
    val title = when {
        files.size == 1 && notes.isEmpty() -> "Novo arquivo em $folder"
        files.size > 1 && notes.isEmpty() -> "${files.size} novos arquivos em $folder"
        files.isEmpty() && notes.size == 1 -> "Nova nota em $folder"
        files.isEmpty() -> "${notes.size} novas notas em $folder"
        else -> "${files.size + notes.size} novos itens em $folder"
    }
    val lines = files + notes.map { it.text }
    return ArrivalSummary(title, lines.filter { it.isNotBlank() }.joinToString("\n"))
}

class ArrivalNotifier(private val context: Context) {
    fun notify(arrivals: List<Arrival>) {
        if (arrivals.isEmpty() || isAppVisible() || !isAllowed()) return
        ensureChannel()
        arrivals.groupBy { it.folderId }.forEach { (folderId, items) ->
            val summary = summarizeArrivals(items)
            val intent = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_FOLDER_ID, folderId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(context, folderId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(summary.title)
                .setContentText(summary.body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(summary.body))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(folderId.hashCode(), notification)
            } catch (_: SecurityException) {
                return
            }
        }
    }

    private fun isAppVisible(): Boolean = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Arquivos recebidos", NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "arrivals"
    }
}
