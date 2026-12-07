package com.hfad.atomgit.ui.org

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.Org
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.OrgRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PageSize = 30

data class OrgListUiState(
    val items: List<Org> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: ApiError? = null,
)

@HiltViewModel
class OrgListViewModel @Inject constructor(
    private val repository: OrgRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OrgListUiState(isLoading = true))
    val state: StateFlow<OrgListUiState> = _state.asStateFlow()

    private var page = 0
    private var job: Job? = null

    init {
        load(reset = true)
    }

    fun refresh() = load(reset = true)

    fun retry() = load(reset = _state.value.items.isEmpty())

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
        _state.value = if (reset) {
            snapshot.copy(isLoading = true, isLoadingMore = false, error = null)
        } else {
            snapshot.copy(isLoadingMore = true, error = null)
        }
        job = viewModelScope.launch {
            when (val result = repository.listMine(page = targetPage, perPage = PageSize)) {
                is ApiResult.Success -> {
                    page = targetPage
                    val known = if (reset) emptySet() else _state.value.items.mapTo(mutableSetOf()) { it.login }
                    val fresh = result.value.items.filterNot { it.login in known }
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
