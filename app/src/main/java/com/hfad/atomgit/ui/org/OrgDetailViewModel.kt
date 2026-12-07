package com.hfad.atomgit.ui.org

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.Org
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.OrgRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PageSize = 30

data class OrgDetailUiState(
    val org: String = "",
    val detail: Org? = null,
    val repos: List<RepoSummary> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: ApiError? = null,
    val reposError: ApiError? = null,
)

@HiltViewModel
class OrgDetailViewModel @Inject constructor(
    private val repository: OrgRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OrgDetailUiState())
    val state: StateFlow<OrgDetailUiState> = _state.asStateFlow()

    private var routeKey: String? = null
    private var page = 0
    private var job: Job? = null

    fun start(org: String) {
        if (routeKey == org) return
        routeKey = org
        _state.value = OrgDetailUiState(org = org)
        load(reset = true)
    }

    fun refresh() = load(reset = true)

    fun retry() = load(reset = _state.value.repos.isEmpty())

    /** 只补组织信息，不重拉项目列表 */
    fun retryMetadata() = load(reset = false, withMetadata = true)

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || current.endReached) return
        if (current.reposError != null) return
        load(reset = false)
    }

    private fun load(reset: Boolean, withMetadata: Boolean = reset) {
        val snapshot = _state.value
        job?.cancel()
        val targetPage = if (reset) 1 else page + 1
        _state.value = if (reset) {
            snapshot.copy(isLoading = true, isLoadingMore = false, error = null, reposError = null)
        } else {
            snapshot.copy(isLoadingMore = true, reposError = null)
        }
        job = viewModelScope.launch {
            if (withMetadata) {
                when (val org = repository.get(snapshot.org)) {
                    is ApiResult.Success -> _state.update { it.copy(detail = org.value) }
                    is ApiResult.Failure -> _state.update {
                        it.copy(isLoading = false, error = org.error)
                    }
                }
            }
            when (val repos = repository.listRepos(snapshot.org, targetPage, PageSize)) {
                is ApiResult.Success -> {
                    page = targetPage
                    val known = if (reset) emptySet() else _state.value.repos.mapTo(mutableSetOf()) { "${it.ownerPath}/${it.path}" }
                    val fresh = repos.value.items.filterNot { "${it.ownerPath}/${it.path}" in known }
                    _state.update {
                        it.copy(
                            repos = if (reset) fresh else it.repos + fresh,
                            isLoading = false,
                            isLoadingMore = false,
                            endReached = repos.value.items.isEmpty(),
                            reposError = null,
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, isLoadingMore = false, reposError = repos.error)
                }
            }
        }
    }
}
