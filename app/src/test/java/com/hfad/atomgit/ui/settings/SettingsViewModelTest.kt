package com.hfad.atomgit.ui.settings

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.alert.AlertMemory
import com.hfad.atomgit.data.model.AuthSession
import com.hfad.atomgit.data.model.ThemeMode
import com.hfad.atomgit.data.repository.LoginResult
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.SessionRepository
import com.hfad.atomgit.data.repository.ThemePreferencesRepository
import com.hfad.atomgit.notification.NotificationScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val themePreferences = FakeThemePreferencesRepository()
    private val notificationPreferences = FakeNotificationPreferences()
    private val scheduler = FakeNotificationScheduler()
    private val sessionRepository = FakeSessionRepository()

    @Test
    fun exposesDefaultThemeMode() {
        val viewModel = viewModel()

        assertEquals(ThemeMode.System, viewModel.themeMode.value)
    }

    @Test
    fun setThemeModeWritesPreference() = runTest {
        val viewModel = viewModel()

        viewModel.setThemeMode(ThemeMode.Dark)
        advanceUntilIdle()

        assertEquals(ThemeMode.Dark, themePreferences.themeMode.value)
        assertEquals(listOf(ThemeMode.Dark), themePreferences.writes)
    }

    @Test
    fun setThemeModeSkipsWhenUnchanged() = runTest {
        val viewModel = viewModel()

        viewModel.setThemeMode(ThemeMode.System)
        advanceUntilIdle()

        assertTrue(themePreferences.writes.isEmpty())
    }

    @Test
    fun logoutDelegatesToSessionRepository() = runTest {
        val viewModel = viewModel()

        viewModel.logout()
        advanceUntilIdle()

        assertTrue(sessionRepository.logoutCalled)
    }

    @Test
    fun enablingAlertsSchedulesSyncAndClearsNotice() = runTest {
        notificationPreferences.saveMemory(AlertMemory(baselined = true, seenKeys = setOf("old")))
        val viewModel = viewModel()
        viewModel.onAlertsPermissionDenied()
        advanceUntilIdle()

        viewModel.setAlertsEnabled(true)
        advanceUntilIdle()

        assertTrue(notificationPreferences.enabled.value)
        assertFalse(notificationPreferences.memory().baselined)
        assertEquals(listOf("cancel", "periodic", "now"), scheduler.calls)
        assertNull(viewModel.alertNotice.value)
    }

    @Test
    fun denyingPermissionKeepsAlertsOff() = runTest {
        val viewModel = viewModel()

        viewModel.onAlertsPermissionDenied()
        advanceUntilIdle()

        assertFalse(notificationPreferences.enabled.value)
        assertEquals(listOf("cancel"), scheduler.calls)
        assertEquals("没有通知权限，系统通知保持关闭", viewModel.alertNotice.value)
    }

    private fun viewModel() = SettingsViewModel(
        themePreferences,
        notificationPreferences,
        scheduler,
        sessionRepository,
    )

    private class FakeThemePreferencesRepository : ThemePreferencesRepository {
        private val _themeMode = MutableStateFlow(ThemeMode.System)
        override val themeMode: StateFlow<ThemeMode> = _themeMode
        val writes = mutableListOf<ThemeMode>()

        override suspend fun setThemeMode(mode: ThemeMode) {
            writes += mode
            _themeMode.value = mode
        }
    }

    private class FakeSessionRepository : SessionRepository {
        override val session = MutableStateFlow<AuthSession?>(null)
        override val expired: StateFlow<Boolean> = MutableStateFlow(false)
        var logoutCalled: Boolean = false

        override suspend fun restore() = Unit

        override suspend fun login(rawToken: String): LoginResult = LoginResult.Success

        override suspend fun refreshProfile(): Boolean = true

        override suspend fun logout() {
            logoutCalled = true
        }
    }

    private class FakeNotificationPreferences : NotificationPreferencesRepository {
        override val enabled = MutableStateFlow(false)
        private var memory = AlertMemory()

        override suspend fun isEnabled(): Boolean = enabled.value

        override suspend fun setEnabled(enabled: Boolean) {
            this.enabled.value = enabled
            if (enabled) memory = memory.copy(baselined = false)
        }

        override suspend fun memory(): AlertMemory = memory

        override suspend fun saveMemory(memory: AlertMemory) {
            this.memory = memory
        }

        override suspend fun clearSeen() {
            memory = AlertMemory(baselined = false, seenKeys = emptySet())
        }

        override suspend fun selectedProjects(): Set<String> = emptySet()

        override suspend fun saveSelectedProjects(keys: Set<String>) = Unit

        override suspend fun clearSelectedProjects() = Unit
    }

    private class FakeNotificationScheduler : NotificationScheduler {
        val calls = mutableListOf<String>()

        override fun ensurePeriodic() {
            calls += "periodic"
        }

        override fun syncNow() {
            calls += "now"
        }

        override fun cancel() {
            calls += "cancel"
        }
    }
}
