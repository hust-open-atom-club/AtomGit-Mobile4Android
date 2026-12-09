package com.hfad.atomgit.ui.issue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.IssueSummary
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.IssueRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PageSize = 30

data class RepoIssuesUiState(
    val owner: String = "",
    val repo: String = "",
    val filter: IssueState = IssueState.Open,
    val items: List<IssueSummary> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: ApiError? = null,
)

@HiltViewModel
class RepoIssuesViewModel @Inject constructor(
    private val repository: IssueRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RepoIssuesUiState())
    val state: StateFlow<RepoIssuesUiState> = _state.asStateFlow()

    private var routeKey: String? = null
    private var page = 0
    private var lastReset = true
    private var job: Job? = null

    fun start(owner: String, repo: String) {
        val key = "$owner/$repo"
        if (routeKey == key) return
        routeKey = key
        _state.value = RepoIssuesUiState(owner = owner, repo = repo)
        load(reset = true)
    }

    fun selectFilter(filter: IssueState) {
        if (_state.value.filter == filter) return
        // 换筛选时先清空，避免新条件请求失败后继续显示旧条件下拉结果
        page = 0
        _state.value = _state.value.copy(
            filter = filter,
            items = emptyList(),
            endReached = false,
            error = null,
        )
        load(reset = true)
    }

    fun refresh() = load(reset = true)

    /** 重试上一次失败的请求类型：刷新失败重拉第一页，翻页失败就重拉对应页 */
    fun retry() = load(reset = lastReset)

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || current.endReached || current.error != null) {
            return
        }
        load(reset = false)
    }

    private fun load(reset: Boolean) {
        val snapshot = _state.value
        job?.cancel()
        val targetPage = if (reset) 1 else page + 1
        lastReset = reset
        _state.value = if (reset) {
            snapshot.copy(isLoading = true, isLoadingMore = false, error = null)
        } else {
            snapshot.copy(isLoadingMore = true, error = null)
        }
        job = viewModelScope.launch {
            val result = repository.listRepo(
                owner = snapshot.owner,
                repo = snapshot.repo,
                state = snapshot.filter,
                page = targetPage,
                perPage = PageSize,
            )
            when (result) {
                is ApiResult.Success -> {
                    page = targetPage
                    val known = if (reset) emptySet() else _state.value.items.mapTo(mutableSetOf()) { it.number }
                    val fresh = result.value.items.filterNot { it.number in known }
                    _state.value = _state.value.copy(
                        items = if (reset) fresh else _state.value.items + fresh,
                        isLoading = false,
                        isLoadingMore = false,
                        endReached = result.value.items.isEmpty(),
                        error = null,
                    )
                }
                is ApiResult.Failure -> _state.value = _state.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = result.error,
                )
            }
        }
    }
}
