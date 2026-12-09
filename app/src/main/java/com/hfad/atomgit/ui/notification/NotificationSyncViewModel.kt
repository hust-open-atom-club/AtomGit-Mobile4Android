package com.hfad.atomgit.ui.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.notification.NotificationOpener
import com.hfad.atomgit.notification.NotificationScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationSyncViewModel @Inject constructor(
    private val preferences: NotificationPreferencesRepository,
    private val scheduler: NotificationScheduler,
    val opener: NotificationOpener,
) : ViewModel() {

    fun onForeground() {
        viewModelScope.launch {
            if (preferences.isEnabled()) scheduler.syncNow()
        }
    }
}
