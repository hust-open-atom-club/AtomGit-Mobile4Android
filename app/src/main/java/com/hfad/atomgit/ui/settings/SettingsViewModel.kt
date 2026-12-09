package com.hfad.atomgit.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.ThemeMode
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.SessionRepository
import com.hfad.atomgit.data.repository.ThemePreferencesRepository
import com.hfad.atomgit.notification.NotificationScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val themePreferences: ThemePreferencesRepository,
    private val notificationPreferences: NotificationPreferencesRepository,
    private val scheduler: NotificationScheduler,
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode

    val alertsEnabled: StateFlow<Boolean> = notificationPreferences.enabled

    private val _alertNotice = MutableStateFlow<String?>(null)
    val alertNotice: StateFlow<String?> = _alertNotice.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        if (themeMode.value == mode) return
        viewModelScope.launch { themePreferences.setThemeMode(mode) }
    }

    fun setAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            notificationPreferences.setEnabled(enabled)
            if (enabled) {
                _alertNotice.value = null
                scheduler.ensurePeriodic()
                scheduler.syncNow()
            } else {
                scheduler.cancel()
            }
        }
    }

    fun onAlertsPermissionDenied() {
        _alertNotice.value = "没有通知权限，系统通知保持关闭"
        viewModelScope.launch {
            notificationPreferences.setEnabled(false)
            scheduler.cancel()
        }
    }

    fun logout() {
        viewModelScope.launch { sessionRepository.logout() }
    }
}
