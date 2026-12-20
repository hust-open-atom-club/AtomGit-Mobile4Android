package com.hfad.atomgit.navigation

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.data.model.UserFeedPage
import com.hfad.atomgit.data.model.RepoFeedPage
import com.hfad.atomgit.data.model.TodoItem
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.TodoListRefresh
import com.hfad.atomgit.data.repository.TodoRepository
import com.hfad.atomgit.data.repository.FeedRepository
import com.hfad.atomgit.data.session.CurrentAccountSource
import com.hfad.atomgit.ui.theme.AtomGitTheme
import com.hfad.atomgit.ui.todo.TodoScreen
import com.hfad.atomgit.ui.todo.TodoViewModel
import com.hfad.atomgit.ui.feed.FeedScreen
import com.hfad.atomgit.ui.feed.FeedViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * 在无 Hilt 环境下验证动态跳转回调与待办入口。
 */
class NavigationSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun feedActivityOpensAssociatedIssue() {
        var opened: Triple<String, String, Int>? = null
        val event = FeedEvent(
            accountId = "acct-1", action = 1, actionName = "commented",
            createdAt = "2026-11-26T12:00:00Z", projectId = 1, projectName = "alice/demo",
            title = "更新了 Issue", authorUsername = "alice", noteId = 9,
            noteableType = "Issue", noteableIid = 12, actionUrl = null,
            projectUrl = "https://atomgit.com/alice/demo",
        )
        val repository = object : FeedRepository {
            override suspend fun listMyEvents(next: String?) =
                ApiResult.Success(UserFeedPage(listOf(event), null))

            override suspend fun listRepoEvents(owner: String, repo: String, page: Int, perPage: Int) =
                ApiResult.Success(RepoFeedPage(emptyList(), false))
        }
        val viewModel = FeedViewModel(repository, SavedStateHandle())
        composeRule.setContent {
            AtomGitTheme {
                FeedScreen(
                    listState = rememberLazyListState(),
                    onOpenIssue = { owner, repo, number, _ -> opened = Triple(owner, repo, number) },
                    onOpenPull = { _, _, _ -> },
                    onOpenRepo = { _, _ -> },
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithTag("screen-feed").assertIsDisplayed()
        composeRule.onNodeWithText("更新了 Issue").performClick()
        composeRule.runOnIdle { assertEquals(Triple("alice", "demo", 12), opened) }
    }

    @Test
    fun todoScreenShowsPendingGroupTabs() {
        val viewModel = TodoViewModel(
            repository = EmptyTodoRepository(),
            accountSource = CurrentAccountSource().apply {
                set(id = "acct-1", login = "alice")
            },
            listRefresh = TodoListRefresh(),
        )

        composeRule.setContent {
            AtomGitTheme {
                TodoScreen(
                    listState = rememberLazyListState(),
                    onOpenIssue = { _, _, _ -> },
                    onOpenPull = { _, _, _ -> },
                    viewModel = viewModel,
                )
            }
        }

        // 模拟器首次起测试 Activity 可能还没挂上 Compose 根，等它出现再断言
        composeRule.waitUntil(10_000) {
            runCatching {
                composeRule.onAllNodesWithTag("screen-todo").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("screen-todo").assertIsDisplayed()
        composeRule.onNodeWithTag("todo-group-Pending").assertIsDisplayed()
        composeRule.onNodeWithTag("todo-source-AssignedIssues").assertIsDisplayed()
    }

    private class EmptyTodoRepository : TodoRepository {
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
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))

        override suspend fun listNeedMyReviewPulls(
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<TodoItem>> = ApiResult.Success(PagedItems(emptyList()))
    }
}
