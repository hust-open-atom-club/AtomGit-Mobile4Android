package com.hfad.atomgit.ui.notification

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.RepoSort
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.model.RepoVisibility
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.alert.AlertMemory
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.NotificationRepository
import com.hfad.atomgit.data.repository.RepoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import com.hfad.atomgit.ui.theme.AtomGitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** 通知列表点击后按通知目标定位到 Issue 或 PR */
class NotificationNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationOpensItsIssueAndPull() {
        var issue: Triple<String, String, Int>? = null
        var pull: Triple<String, String, Int>? = null
        val viewModel = NotificationViewModel(
            notifications = FakeNotificationRepository(
                listOf(
                    item("1", NotificationTarget.Issue("alice", "demo", 12), "新的 Issue 通知"),
                    item("2", NotificationTarget.PullRequest("alice", "demo", 7), "新的 PR 通知"),
                ),
            ),
            repos = FakeRepoRepository(),
            preferences = FakeNotificationPreferences(setOf("alice/demo")),
        )

        composeRule.setContent {
            AtomGitTheme {
                NotificationScreen(
                    listState = rememberLazyListState(),
                    onOpenIssue = { owner, repo, number -> issue = Triple(owner, repo, number) },
                    onOpenPull = { owner, repo, number -> pull = Triple(owner, repo, number) },
                    onOpenRepo = { _, _ -> },
                    viewModel = viewModel,
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("新的 Issue 通知").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("新的 Issue 通知").performClick()
        composeRule.runOnIdle { assertEquals(Triple("alice", "demo", 12), issue) }
        assertNull(pull)

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("新的 PR 通知").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("新的 PR 通知").performClick()
        composeRule.runOnIdle { assertEquals(Triple("alice", "demo", 7), pull) }
    }

    private fun item(id: String, target: NotificationTarget, content: String) = NotificationItem(
        id = id,
        owner = "alice",
        repo = "demo",
        content = content,
        type = "issue",
        unread = true,
        updatedAt = null,
        updatedAtMillis = 1_000L,
        htmlUrl = null,
        actorLogin = "bob",
        actorName = null,
        actorAvatarUrl = null,
        target = target,
    )

    private class FakeNotificationRepository(
        private val items: List<NotificationItem>,
    ) : NotificationRepository {
        override suspend fun listRepo(
            owner: String,
            repo: String,
            unread: Boolean,
            page: Int,
            perPage: Int,
        ): ApiResult<List<NotificationItem>> =
            ApiResult.Success(if (page == 1) items else emptyList())

        override suspend fun markRead(
            owner: String,
            repo: String,
            ids: List<String>,
        ): ApiResult<Unit> = ApiResult.Success(Unit)
    }

    private class FakeRepoRepository : RepoRepository {
        override suspend fun listMine(
            query: String,
            visibility: RepoVisibility,
            sort: RepoSort,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<RepoSummary>> = ApiResult.Success(
            PagedItems(listOf(RepoSummary(ownerPath = "alice", path = "demo", name = "demo"))),
        )

        override suspend fun countMine(): Long? = 1
    }

    private class FakeNotificationPreferences(
        private var selected: Set<String>,
    ) : NotificationPreferencesRepository {
        override val enabled = MutableStateFlow(false)
        override suspend fun isEnabled(): Boolean = false
        override suspend fun setEnabled(enabled: Boolean) = Unit
        override suspend fun memory(): AlertMemory = AlertMemory()
        override suspend fun saveMemory(memory: AlertMemory) = Unit
        override suspend fun clearSeen() = Unit
        override suspend fun selectedProjects(): Set<String> = selected
        override suspend fun saveSelectedProjects(keys: Set<String>) {
            selected = keys
        }
        override suspend fun clearSelectedProjects() {
            selected = emptySet()
        }
    }
}
