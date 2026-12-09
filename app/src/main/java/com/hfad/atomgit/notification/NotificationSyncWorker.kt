package com.hfad.atomgit.notification

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hfad.atomgit.data.alert.NotificationAlertSync
import com.hfad.atomgit.data.repository.SessionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class NotificationSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val session: SessionRepository,
    private val sync: NotificationAlertSync,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // WorkManager 可能在界面进程被杀掉后单独拉起。登录只在打开界面时恢复，
        // 这里要先把已保存的会话写回内存，否则同步会以为没有账号而直接结束。
        session.restore()
        sync.sync()
        return Result.success()
    }
}
