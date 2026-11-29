package com.hfad.atomgit.ui.feed

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.data.model.FeedPullRef
import com.hfad.atomgit.data.model.FeedPullSummary
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.remote.error.map
import com.hfad.atomgit.data.repository.FeedRepository
import com.hfad.atomgit.data.repository.mapping.parseNotificationTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

data class FeedProject(val owner: String, val repo: String) {
    val key: String get() = "$owner/$repo"
}

data class FeedPageState(
    val items: List<FeedEvent> = emptyList(),
    val loaded: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val next: String? = null,
    val page: Int = 0,
    val syncedAt: Long? = null,
    val error: ApiError? = null,
    val failedRefresh: Boolean = false,
    val restoreToPage: Int = 0,
) {
    val isRestoring: Boolean get() = restoreToPage > page && !endReached
}

enum class FeedSource { Mine, Project }

data class FeedUiState(
    val project: FeedProject? = null,
    val feed: FeedPageState = FeedPageState(),
    val source: FeedSource = if (project == null) FeedSource.Mine else FeedSource.Project,
) {
    val needsProject: Boolean get() = source == FeedSource.Project && project == null
}

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val repository: FeedRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val restoredProject = savedStateHandle.get<String>("feed.owner")?.let { owner ->
        savedStateHandle.get<String>("feed.repo")?.let { FeedProject(owner, it) }
    }
    private val restoredSource = FeedSource.entries.firstOrNull {
        it.name == savedStateHandle.get<String>("feed.source")
    } ?: if (restoredProject == null) FeedSource.Mine else FeedSource.Project
    private var lastProject = savedStateHandle.get<String>("feed.lastOwner")?.let { owner ->
        savedStateHandle.get<String>("feed.lastRepo")?.let { FeedProject(owner, it) }
    } ?: restoredProject
    private val _state = MutableStateFlow(FeedUiState(project = restoredProject, source = restoredSource))
    val state = _state.asStateFlow()
    private val pages = mutableMapOf<String, FeedPageState>()
    private var job: Job? = null
    private var started = false
    private val _pullSummaries = MutableStateFlow<Map<FeedPullRef, FeedPullSummary?>>(emptyMap())
    val pullSummaries = _pullSummaries.asStateFlow()
    private val pullJobs = mutableMapOf<FeedPullRef, Job>()
    private val pullRequests = Semaphore(2)

    fun loadPullSummary(pull: FeedPullRef) {
        if (pull in _pullSummaries.value || pull in pullJobs) return
        val request = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                val summary = pullRequests.withPermit { repository.getPullSummary(pull) }
                coroutineContext.ensureActive()
                _pullSummaries.value += (pull to summary)
            } finally {
                if (pullJobs[pull] === coroutineContext[Job]) pullJobs.remove(pull)
            }
        }
        pullJobs[pull] = request
        request.start()
    }

    fun start() {
        if (started) return
        started = true
        load(reset = true, restoreToPage = savedPageCount(_state.value.project))
    }

    fun selectProject(project: FeedProject?) {
        switchSource(project, if (project == null) FeedSource.Mine else FeedSource.Project)
    }

    fun selectSource(source: FeedSource) {
        switchSource(if (source == FeedSource.Project) lastProject else null, source)
    }

    fun clearProject() {
        lastProject = null
        savedStateHandle.remove<String>("feed.lastOwner")
        savedStateHandle.remove<String>("feed.lastRepo")
        switchSource(null, FeedSource.Project)
    }

    private fun switchSource(project: FeedProject?, source: FeedSource) {
        val current = _state.value
        if (project == current.project && source == current.source) return
        job?.cancel()
        if (!current.needsProject) {
            pages[sourceKey(current.project)] = current.feed.copy(isLoading = false, isLoadingMore = false)
        }
        savedStateHandle["feed.owner"] = project?.owner
        savedStateHandle["feed.repo"] = project?.repo
        savedStateHandle["feed.source"] = source.name
        lastProject = project ?: lastProject
        savedStateHandle["feed.lastOwner"] = lastProject?.owner
        savedStateHandle["feed.lastRepo"] = lastProject?.repo
        if (source == FeedSource.Project && project == null) {
            _state.value = FeedUiState(source = source)
            return
        }
        val cached = pages[sourceKey(project)] ?: FeedPageState()
        _state.value = FeedUiState(project, cached, source)
        if (!cached.loaded || cached.isRestoring) {
            load(
                reset = !cached.loaded,
                restoreToPage = if (cached.loaded) cached.restoreToPage else savedPageCount(project),
            )
        }
    }

    fun refresh() {
        pullJobs.values.toList().forEach { it.cancel() }
        pullJobs.clear()
        _pullSummaries.value = emptyMap()
        load(reset = true)
    }

    fun loadMore() {
        val feed = _state.value.feed
        if (!feed.loaded || feed.isLoading || feed.isLoadingMore || feed.isRestoring || feed.endReached || feed.error != null) return
        load(reset = false)
    }

    fun retry() {
        val feed = _state.value.feed
        if (feed.isLoading || feed.isLoadingMore) return
        load(reset = !feed.loaded || feed.failedRefresh, restoreToPage = feed.restoreToPage)
    }

    private fun load(reset: Boolean, restoreToPage: Int = 0) {
        if (_state.value.needsProject) return
        job?.cancel()
        val snapshot = _state.value
        var previous = snapshot.feed
        _state.value = snapshot.copy(feed = previous.copy(
            isLoading = reset,
            isLoadingMore = !reset,
            error = null,
            restoreToPage = restoreToPage,
        ))
        job = viewModelScope.launch {
            val project = snapshot.project
            var resetPage = reset
            while (true) {
                val requestedNext = if (resetPage) null else previous.next
                val requestedPage = if (resetPage) 1 else previous.page + 1
                val result = if (project == null) {
                    repository.listMyEvents(requestedNext).map {
                        // 游标重复时停止续页，避免反复请求同一批动态
                        EventPage(it.items, it.next, it.next.isNullOrBlank() || it.next == requestedNext)
                    }
                } else {
                    repository.listRepoEvents(project.owner, project.repo, requestedPage, 20).map {
                        EventPage(it.items, null, !it.hasNextPage)
                    }
                }
                coroutineContext.ensureActive()
                val updated = when (result) {
                    is ApiResult.Success -> {
                        val page = result.value
                        val items = (if (resetPage) page.items else previous.items + page.items)
                            .distinctBy { it.dedupeKey }
                            .sortedByDescending { parseNotificationTime(it.createdAt) ?: Long.MIN_VALUE }
                        val restoring = restoreToPage > requestedPage && !page.endReached
                        FeedPageState(
                            items = items,
                            loaded = true,
                            isLoadingMore = restoring,
                            endReached = page.endReached,
                            next = page.next,
                            page = requestedPage,
                            syncedAt = System.currentTimeMillis(),
                            restoreToPage = if (restoring) restoreToPage else 0,
                        ).also {
                            savedStateHandle[pageCountKey(project)] = maxOf(it.page, it.restoreToPage)
                        }
                    }
                    is ApiResult.Failure -> previous.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = result.error,
                        failedRefresh = resetPage,
                        restoreToPage = restoreToPage,
                    )
                }
                pages[sourceKey(project)] = updated
                _state.value = snapshot.copy(feed = updated)
                if (result is ApiResult.Failure || !updated.isRestoring) break
                previous = updated
                resetPage = false
            }
        }
    }

    private fun sourceKey(project: FeedProject?): String = project?.key ?: "@me"

    private fun pageCountKey(project: FeedProject?): String = "feed.pages.${sourceKey(project)}"

    private fun savedPageCount(project: FeedProject?): Int = savedStateHandle[pageCountKey(project)] ?: 0

    private data class EventPage(val items: List<FeedEvent>, val next: String?, val endReached: Boolean)
}
