package com.hfad.atomgit.ui.todo

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hfad.atomgit.data.model.CodeViewerPreferences
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.model.TodoAssignee
import com.hfad.atomgit.data.model.TodoItem
import com.hfad.atomgit.data.model.TodoKind
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.CodeViewerPreferencesRepository
import com.hfad.atomgit.data.repository.PullRepository
import com.hfad.atomgit.data.repository.TodoListRefresh
import com.hfad.atomgit.data.repository.TodoRepository
import com.hfad.atomgit.data.session.CurrentAccountSource
import com.hfad.atomgit.navigation.PullDetailRoute
import com.hfad.atomgit.ui.pull.PullDetailScreen
import com.hfad.atomgit.ui.pull.PullDetailViewModel
import com.hfad.atomgit.ui.theme.AtomGitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Rule
import org.junit.Test

/** 详情里批准 PR 后回到待办列表，该事项从待批准分类消失 */
class TodoWriteBackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun approvingPullRemovesItFromPendingList() {
        val account = CurrentAccountSource().apply { set(id = "acct-1", login = "alice") }
        val refresh = TodoListRefresh()
        val pullRepository = FakePullRepository()
        val todoRepository = FakeTodoRepository { if (pullRepository.approved) emptyList() else listOf(pendingPull()) }
        val todoViewModel = TodoViewModel(todoRepository, account, refresh)
        val pullViewModel = PullDetailViewModel(pullRepository, account, refresh, FixedCodePreferences())
        var showPull by mutableStateOf(false)

        composeRule.setContent {
            AtomGitTheme {
                if (showPull) {
                    PullDetailScreen(
                        route = PullDetailRoute("alice", "demo", 7),
                        onBack = { showPull = false },
                        viewModel = pullViewModel,
                    )
                } else {
                    TodoScreen(
                        listState = rememberLazyListState(),
                        onOpenIssue = { _, _, _ -> },
                        onOpenPull = { _, _, _ -> showPull = true },
                        viewModel = todoViewModel,
                    )
                }
            }
        }

        composeRule.onNodeWithTag("todo-source-NeedMyApprove").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("待批准的 PR").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("待批准的 PR").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("pull-approve").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("pull-approve").performClick()
        composeRule.waitUntil(5_000) { pullRepository.approved }

        composeRule.onNodeWithTag("pull-detail-back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("待批准的 PR").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun pendingPull() = TodoItem(
        accountId = "acct-1",
        kind = TodoKind.PullRequest,
        number = 7,
        title = "待批准的 PR",
        repoPath = "alice/demo",
        htmlUrl = null,
        updatedAt = null,
        state = "open",
        assignees = listOf(TodoAssignee(login = "alice", accept = false)),
    )

    private class FakePullRepository : PullRepository {
        var approved = false

        override suspend fun listRepo(
            owner: String,
            repo: String,
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<PullSummary>> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun get(owner: String, repo: String, number: Int): ApiResult<PullDetail> =
            ApiResult.Success(
                PullDetail(
                    number = 7,
                    title = "待批准的 PR",
                    body = null,
                    state = "open",
                    mergedAt = null,
                    mergeable = true,
                    htmlUrl = null,
                    createdAt = null,
                    updatedAt = null,
                    authorLogin = "bob",
                    authorName = null,
                    headRef = "feature",
                    headSha = "aaa",
                    baseRef = "main",
                    baseSha = "bbb",
                ),
            )

        override suspend fun listFiles(
            owner: String,
            repo: String,
            number: Int,
        ): ApiResult<List<PullFileChange>> = ApiResult.Success(emptyList())

        override suspend fun listComments(
            owner: String,
            repo: String,
            number: Int,
            page: Int,
            perPage: Int,
        ): ApiResult<List<PullComment>> = ApiResult.Success(emptyList())

        override suspend fun createComment(
            owner: String,
            repo: String,
            number: Int,
            body: String,
        ): ApiResult<PullComment> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun approve(owner: String, repo: String, number: Int): ApiResult<Unit> {
            approved = true
            return ApiResult.Success(Unit)
        }

        override suspend fun merge(owner: String, repo: String, number: Int): ApiResult<Unit> =
            ApiResult.Failure(ApiError.Unexpected())

        override suspend fun close(owner: String, repo: String, number: Int): ApiResult<Unit> =
            ApiResult.Failure(ApiError.Unexpected())
    }

    private class FakeTodoRepository(
        private val pending: () -> List<TodoItem>,
    ) : TodoRepository {
        override suspend fun listAssignedOpenIssues(
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))

        override suspend fun listCreatedIssues(
            state: IssueState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))

        override suspend fun listCreatedByMePulls(
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))

        override suspend fun listNeedMyApprovePulls(
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> =
            ApiResult.Success(PagedItems(if (page == 1) pending() else emptyList()))

        override suspend fun listNeedMyReviewPulls(
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))
    }

    private class FixedCodePreferences : CodeViewerPreferencesRepository {
        override val preferences: StateFlow<CodeViewerPreferences> = MutableStateFlow(CodeViewerPreferences())
        override suspend fun setShowLineNumbers(enabled: Boolean) = Unit
        override suspend fun setAlwaysDarkTheme(enabled: Boolean) = Unit
        override suspend fun setOverrideSystemFontSize(enabled: Boolean) = Unit
        override suspend fun setFontSizeSp(sizeSp: Int) = Unit
        override suspend fun setWordWrap(enabled: Boolean) = Unit
    }
}
