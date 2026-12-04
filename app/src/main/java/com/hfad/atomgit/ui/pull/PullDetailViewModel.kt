package com.hfad.atomgit.ui.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hfad.atomgit.data.model.CodeViewerPreferences
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.model.sameReviewTarget
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.CodeViewerPreferencesRepository
import com.hfad.atomgit.data.repository.PullRepository
import com.hfad.atomgit.data.repository.TodoListRefresh
import com.hfad.atomgit.data.session.CurrentAccountSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal const val PullCommentPageSize = 30

internal const val PullStaleNotice = "PR 已变化，请重新查看后再操作"
internal const val PullApproveNotMerged = "批准已提交，PR 尚未合并"
internal const val PullSyncRereadFailed = "PR 回读失败，状态尚待同步"
internal const val PullWriteUnconfirmed = "操作已返回，但回读仍未确认状态变化"
internal const val PullMergeUncertain = "合并结果不确定，请刷新确认后再试"
internal const val PullCloseUncertain = "关闭结果不确定，请刷新确认后再试"
internal const val PullApproveUncertain = "批准结果不确定，请刷新确认后再试"
internal const val PullCommentUncertain = "评论结果不确定，请刷新确认后再发送"

data class PullDetailUiState(
    val owner: String = "",
    val repo: String = "",
    val number: Int = 0,
    val pull: PullDetail? = null,
    val files: List<PullFileChange> = emptyList(),
    val comments: List<PullComment> = emptyList(),
    val commentPage: Int = 0,
    val commentsEndReached: Boolean = false,
    val draft: String = "",
    val isLoading: Boolean = false,
    val isLoadingFiles: Boolean = false,
    val isLoadingComments: Boolean = false,
    val isPosting: Boolean = false,
    val isActing: Boolean = false,
    val error: ApiError? = null,
    val filesError: ApiError? = null,
    val commentsError: ApiError? = null,
    val postError: ApiError? = null,
    val actionError: ApiError? = null,
    /** 写成功后的回读没能确认时保留原内容，并说明尚待同步。 */
    val syncMessage: String? = null,
    /** 已变化、或批准成功但 PR 仍打开。不是完成态。 */
    val notice: String? = null,
)

private enum class PullAction {
    Approve,
    Merge,
    Close,
}

@HiltViewModel
class PullDetailViewModel @Inject constructor(
    private val repository: PullRepository,
    private val accountSource: CurrentAccountSource,
    private val listRefresh: TodoListRefresh,
    codePreferencesRepository: CodeViewerPreferencesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PullDetailUiState())
    val state: StateFlow<PullDetailUiState> = _state.asStateFlow()
    val codePreferences: StateFlow<CodeViewerPreferences> = codePreferencesRepository.preferences

    private var routeKey: String? = null
    private var loadJob: Job? = null

    fun start(owner: String, repo: String, number: Int) {
        val key = "$owner/$repo#$number"
        if (routeKey == key) return
        routeKey = key
        loadJob?.cancel()
        _state.value = PullDetailUiState(owner = owner, repo = repo, number = number)
        refresh()
    }

    fun refresh() {
        val current = _state.value
        if (current.isActing || current.isPosting) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch { load() }
    }

    fun retry() {
        if (_state.value.pull == null) refresh() else retryComments()
    }

    fun retryFiles() {
        val current = _state.value
        if (current.isLoadingFiles || current.isActing) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingFiles = true, filesError = null) }
            when (val result = repository.listFiles(current.owner, current.repo, current.number)) {
                is ApiResult.Success -> _state.update {
                    it.copy(isLoadingFiles = false, files = result.value, filesError = null)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoadingFiles = false, filesError = result.error)
                }
            }
        }
    }

    fun updateDraft(value: String) {
        _state.update { it.copy(draft = value, postError = null) }
    }

    fun loadMoreComments() {
        val current = _state.value
        if (current.isLoading || current.isLoadingComments || current.isPosting || current.isActing) return
        if (current.commentsEndReached || current.commentsError != null) return
        if (current.commentPage <= 0) return
        val page = current.commentPage + 1
        _state.update { it.copy(isLoadingComments = true) }
        viewModelScope.launch {
            when (val result = repository.listComments(current.owner, current.repo, current.number, page, PullCommentPageSize)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isLoadingComments = false,
                        comments = mergeComments(it.comments, result.value),
                        commentPage = page,
                        commentsEndReached = result.value.size < PullCommentPageSize,
                        commentsError = null,
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoadingComments = false, commentsError = result.error)
                }
            }
        }
    }

    fun retryComments() {
        val current = _state.value
        if (current.comments.isEmpty()) {
            viewModelScope.launch { reloadFirstComments() }
        } else {
            _state.update { it.copy(commentsError = null) }
            loadMoreComments()
        }
    }

    /**
     * 评论 2xx 只把新评论并入列表，不把 PR 标成已合并或已关闭。
     * 随后回读；回读失败则保留原详情并标记尚待同步。
     */
    fun postComment() {
        val current = _state.value
        val body = current.draft.trim()
        if (body.isEmpty() || current.isPosting || current.isActing || current.pull == null) return
        _state.update { it.copy(isPosting = true, postError = null) }
        viewModelScope.launch {
            when (val result = repository.createComment(current.owner, current.repo, current.number, body)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isPosting = false,
                            draft = "",
                            comments = mergeComments(it.comments, listOf(result.value)),
                            commentsError = null,
                            postError = null,
                            notice = null,
                            actionError = null,
                        )
                    }
                    rereadPull(uncertainMessage = null)
                    listRefresh.markStale()
                }
                is ApiResult.Failure -> if (result.error == ApiError.WriteUncertain) {
                    confirmUncertainComment(body)
                } else {
                    _state.update { it.copy(isPosting = false, postError = result.error) }
                }
            }
        }
    }

    fun approve() = runAction(PullAction.Approve)

    fun merge() = runAction(PullAction.Merge)

    fun close() = runAction(PullAction.Close)

    private fun runAction(action: PullAction) {
        val current = _state.value
        val viewed = current.pull ?: return
        if (viewed.status != PullStatus.Open || current.isActing || current.isPosting) return
        _state.update { it.copy(isActing = true, actionError = null, syncMessage = null, notice = null) }
        viewModelScope.launch {
            when (val fresh = repository.get(current.owner, current.repo, current.number)) {
                is ApiResult.Failure -> _state.update {
                    it.copy(isActing = false, syncMessage = PullSyncRereadFailed)
                }
                is ApiResult.Success -> {
                    if (fresh.value.status != PullStatus.Open || !viewed.sameReviewTarget(fresh.value)) {
                        _state.update {
                            it.copy(isActing = false, pull = fresh.value, notice = PullStaleNotice)
                        }
                        listRefresh.markStale()
                        return@launch
                    }
                    when (val write = dispatch(action, current)) {
                        is ApiResult.Success -> finishWrite(action)
                        is ApiResult.Failure -> if (write.error == ApiError.WriteUncertain) {
                            confirmUncertainAction(action)
                        } else {
                            applyRejectedWrite(write.error)
                        }
                    }
                }
            }
        }
    }

    private suspend fun dispatch(action: PullAction, current: PullDetailUiState): ApiResult<Unit> =
        when (action) {
            PullAction.Approve -> repository.approve(current.owner, current.repo, current.number)
            PullAction.Merge -> repository.merge(current.owner, current.repo, current.number)
            PullAction.Close -> repository.close(current.owner, current.repo, current.number)
        }

    private suspend fun finishWrite(action: PullAction) {
        val current = _state.value
        when (val reread = repository.get(current.owner, current.repo, current.number)) {
            is ApiResult.Success -> {
                val notice = when (action) {
                    PullAction.Approve ->
                        if (reread.value.status != PullStatus.Merged) PullApproveNotMerged else null
                    PullAction.Merge ->
                        if (reread.value.status != PullStatus.Merged) PullWriteUnconfirmed else null
                    PullAction.Close ->
                        if (reread.value.status == PullStatus.Open) PullWriteUnconfirmed else null
                }
                _state.update {
                    it.copy(
                        isActing = false,
                        pull = reread.value,
                        error = null,
                        notice = notice,
                        syncMessage = null,
                        actionError = null,
                    )
                }
                listRefresh.markStale()
            }
            is ApiResult.Failure -> {
                _state.update { it.copy(isActing = false, syncMessage = PullSyncRereadFailed) }
                listRefresh.markStale()
            }
        }
    }

    private suspend fun applyRejectedWrite(error: ApiError) {
        val current = _state.value
        val viewed = current.pull
        val reread = repository.get(current.owner, current.repo, current.number)
        _state.update {
            it.copy(
                isActing = false,
                actionError = error,
                pull = if (reread is ApiResult.Success) reread.value else it.pull,
            )
        }
        if (reread is ApiResult.Success && viewed != null && !viewed.sameReviewTarget(reread.value)) {
            listRefresh.markStale()
        }
    }

    private suspend fun confirmUncertainAction(action: PullAction) {
        val current = _state.value
        val before = current.pull
        when (val reread = repository.get(current.owner, current.repo, current.number)) {
            is ApiResult.Success -> {
                val confirmed = when (action) {
                    PullAction.Merge -> reread.value.status == PullStatus.Merged
                    PullAction.Close -> reread.value.status != PullStatus.Open
                    PullAction.Approve -> approveLanded(before, reread.value)
                }
                if (confirmed) {
                    val notice = if (action == PullAction.Approve && reread.value.status != PullStatus.Merged) {
                        PullApproveNotMerged
                    } else {
                        null
                    }
                    _state.update {
                        it.copy(
                            isActing = false,
                            pull = reread.value,
                            syncMessage = null,
                            actionError = null,
                            notice = notice,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isActing = false,
                            pull = reread.value,
                            syncMessage = uncertainMessage(action),
                            actionError = null,
                        )
                    }
                }
                listRefresh.markStale()
            }
            is ApiResult.Failure -> {
                _state.update { it.copy(isActing = false, syncMessage = uncertainMessage(action)) }
                listRefresh.markStale()
            }
        }
    }

    private suspend fun load() {
        val current = _state.value
        _state.update {
            it.copy(
                isLoading = true,
                isLoadingFiles = true,
                isLoadingComments = true,
                error = null,
                filesError = null,
                commentsError = null,
                syncMessage = null,
                notice = null,
            )
        }
        coroutineScope {
            val pullDeferred = async { repository.get(current.owner, current.repo, current.number) }
            val filesDeferred = async { repository.listFiles(current.owner, current.repo, current.number) }
            val commentsDeferred = async {
                repository.listComments(current.owner, current.repo, current.number, page = 1, perPage = PullCommentPageSize)
            }
            val pullResult = pullDeferred.await()
            val filesResult = filesDeferred.await()
            val commentsResult = commentsDeferred.await()
            _state.update { state ->
                val withPull = when (pullResult) {
                    is ApiResult.Success -> state.copy(pull = pullResult.value, error = null)
                    is ApiResult.Failure -> state.copy(error = pullResult.error)
                }
                val withFiles = when (filesResult) {
                    is ApiResult.Success -> withPull.copy(isLoadingFiles = false, files = filesResult.value, filesError = null)
                    is ApiResult.Failure -> withPull.copy(isLoadingFiles = false, filesError = filesResult.error)
                }
                when (commentsResult) {
                    is ApiResult.Success -> withFiles.copy(
                        isLoading = false,
                        isLoadingComments = false,
                        comments = commentsResult.value,
                        commentPage = 1,
                        commentsEndReached = commentsResult.value.size < PullCommentPageSize,
                        commentsError = null,
                    )
                    is ApiResult.Failure -> withFiles.copy(
                        isLoading = false,
                        isLoadingComments = false,
                        commentsError = commentsResult.error,
                    )
                }
            }
        }
    }

    private suspend fun reloadFirstComments() {
        val current = _state.value
        _state.update { it.copy(isLoadingComments = true, commentsError = null) }
        when (val result = repository.listComments(current.owner, current.repo, current.number, page = 1, perPage = PullCommentPageSize)) {
            is ApiResult.Success -> _state.update {
                it.copy(
                    isLoadingComments = false,
                    comments = result.value,
                    commentPage = 1,
                    commentsEndReached = result.value.size < PullCommentPageSize,
                    commentsError = null,
                )
            }
            is ApiResult.Failure -> _state.update {
                it.copy(isLoadingComments = false, commentsError = result.error)
            }
        }
    }

    private suspend fun rereadPull(uncertainMessage: String?) {
        val current = _state.value
        when (val result = repository.get(current.owner, current.repo, current.number)) {
            is ApiResult.Success -> _state.update {
                it.copy(pull = result.value, error = null, syncMessage = uncertainMessage)
            }
            is ApiResult.Failure -> _state.update {
                it.copy(syncMessage = uncertainMessage ?: PullSyncRereadFailed)
            }
        }
    }

    private suspend fun confirmUncertainComment(body: String) {
        val current = _state.value
        val reloaded = repository.listComments(
            current.owner,
            current.repo,
            current.number,
            page = 1,
            perPage = PullCommentPageSize,
        )
        val login = accountSource.get()?.login
        when (reloaded) {
            is ApiResult.Success -> {
                val matched = reloaded.value.any { comment ->
                    comment.body?.trim() == body && (login.isNullOrBlank() || comment.authorLogin == login)
                }
                if (matched) {
                    _state.update {
                        it.copy(
                            isPosting = false,
                            comments = reloaded.value,
                            commentPage = 1,
                            commentsEndReached = reloaded.value.size < PullCommentPageSize,
                            commentsError = null,
                            draft = "",
                            postError = null,
                        )
                    }
                    rereadPull(uncertainMessage = null)
                    listRefresh.markStale()
                } else {
                    _state.update {
                        it.copy(
                            isPosting = false,
                            comments = reloaded.value,
                            commentPage = 1,
                            commentsEndReached = reloaded.value.size < PullCommentPageSize,
                            commentsError = null,
                            syncMessage = PullCommentUncertain,
                            postError = null,
                        )
                    }
                }
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    isPosting = false,
                    commentsError = reloaded.error,
                    syncMessage = PullCommentUncertain,
                    postError = null,
                )
            }
        }
    }
}

private fun uncertainMessage(action: PullAction): String = when (action) {
    PullAction.Approve -> PullApproveUncertain
    PullAction.Merge -> PullMergeUncertain
    PullAction.Close -> PullCloseUncertain
}

private fun approveLanded(before: PullDetail?, after: PullDetail): Boolean {
    if (before == null) return false
    return before.assignees.any { previous ->
        if (previous.accept == true) return@any false
        val login = previous.login ?: return@any false
        after.assignees.any { it.login.equals(login, ignoreCase = true) && it.accept == true }
    }
}

private fun mergeComments(existing: List<PullComment>, incoming: List<PullComment>): List<PullComment> {
    if (incoming.isEmpty()) return existing
    val knownIds = existing.mapNotNull { it.id }.toMutableSet()
    val appended = incoming.filter { comment ->
        val id = comment.id
        id == null || knownIds.add(id)
    }
    return existing + appended
}
