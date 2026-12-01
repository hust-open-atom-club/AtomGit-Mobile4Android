package com.hfad.atomgit.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.AuthSession
import com.hfad.atomgit.data.model.ProfileCounts
import com.hfad.atomgit.data.repository.RepoRepository
import com.hfad.atomgit.data.repository.SessionRepository
import com.hfad.atomgit.data.repository.UserProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

private const val MinRefreshMillis = 800L

/**
 * 我的页 ViewModel
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: SessionRepository,
    private val repoRepository: RepoRepository,
    private val userProfileRepository: UserProfileRepository,
) : ViewModel() {

    val session: StateFlow<AuthSession?> = repository.session

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _refreshFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val refreshFailed: SharedFlow<Unit> = _refreshFailed.asSharedFlow()

    private val _counts = MutableStateFlow(ProfileCounts())
    val counts: StateFlow<ProfileCounts> = _counts.asStateFlow()

    init {
        viewModelScope.launch {
            repository.session
                .map { it?.login?.takeIf(String::isNotBlank) }
                .distinctUntilChanged()
                .collectLatest { login ->
                    if (login == null) {
                        _counts.value = ProfileCounts()
                    } else {
                        loadCounts(login)
                    }
                }
        }
    }

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                repository.session.value?.login?.takeIf { it.isNotBlank() }?.let { loadCounts(it) }
                val ok = coroutineScope {
                    val refresh = async { repository.refreshProfile() }
                    delay(MinRefreshMillis.milliseconds)
                    refresh.await()
                }
                if (!ok) {
                    _refreshFailed.tryEmit(Unit)
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    private suspend fun loadCounts(login: String) {
        val remote = userProfileRepository.counts(login)
        _counts.value = remote.copy(repos = repoRepository.countMine() ?: remote.repos)
    }
}
