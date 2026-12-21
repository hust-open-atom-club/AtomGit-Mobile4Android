package com.hfad.atomgit.notification

import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.SessionRepository
import com.hfad.atomgit.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 登录且开关打开时保持定时同步。
 * 启动时会话还是空的，不能当成退出登录。
 */
@Singleton
class NotificationSyncLifecycle @Inject constructor(
    private val session: SessionRepository,
    private val preferences: NotificationPreferencesRepository,
    private val scheduler: NotificationScheduler,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            var wasLoggedIn = false
            combine(session.session, preferences.enabled) { account, enabled ->
                (account != null) to enabled
            }.collect { (loggedIn, enabled) ->
                if (loggedIn) {
                    wasLoggedIn = true
                    if (enabled) scheduler.ensurePeriodic() else scheduler.cancel()
                } else if (wasLoggedIn) {
                    wasLoggedIn = false
                    scheduler.cancel()
                    preferences.clearSeen()
                    preferences.clearSelectedProjects()
                }
            }
        }
    }
}
