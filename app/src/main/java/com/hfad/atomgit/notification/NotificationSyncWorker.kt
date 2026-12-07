package com.hfad.atomgit.notification

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hfad.atomgit.data.alert.NotificationAlertSync
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class NotificationSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: NotificationAlertSync,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        sync.sync()
        return Result.success()
    }
}
