package com.archieapps.relay.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class SyncScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context.applicationContext)
    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun scheduleNow() {
        val request = OneTimeWorkRequestBuilder<PushWorker>()
            .setConstraints(connected)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork("relay-push", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun scheduleRetry(delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<PushWorker>()
            .setConstraints(connected)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork("relay-push-retry", ExistingWorkPolicy.REPLACE, request)
    }

    fun scheduleRefresh() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected)
            .build()
        workManager.enqueueUniqueWork("relay-refresh", ExistingWorkPolicy.KEEP, request)
    }

    fun schedulePeriodic() {
        workManager.cancelUniqueWork("fles-sync-now")
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connected)
            .build()
        workManager.enqueueUniquePeriodicWork("fles-sync-periodic", ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
