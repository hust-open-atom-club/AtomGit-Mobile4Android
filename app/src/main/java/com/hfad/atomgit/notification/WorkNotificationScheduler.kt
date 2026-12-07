package com.hfad.atomgit.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val PeriodicName = "notification-alert-periodic"
private const val OnceName = "notification-alert-once"

/** 周期不能短于 15 分钟，这是 WorkManager 允许的下限。 */
@Singleton
class WorkNotificationScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NotificationScheduler {
    override fun ensurePeriodic() {
        val request = PeriodicWorkRequestBuilder<NotificationSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connected())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PeriodicName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override fun syncNow() {
        val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .setConstraints(connected())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            OnceName,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancel() {
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(PeriodicName)
        manager.cancelUniqueWork(OnceName)
    }

    private fun connected() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
}
