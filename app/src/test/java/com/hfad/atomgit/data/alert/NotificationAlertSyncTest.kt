package com.hfad.atomgit.data.alert

import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.RepoSort
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.model.RepoVisibility
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.NotificationRepository
import com.hfad.atomgit.data.repository.RepoRepository
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAlertSyncTest {

    private val notifications = FakeNotificationRepository()
    private val repos = FakeRepoRepository()
    private val account = CurrentAccountSource().apply { set(id = "acct-1", login = "alice") }
    private val preferences = FakeNotificationPreferences()
    private val notifier = FakeSystemNotifier()
    private val permission = NotificationPermission { true }

    private val sync = NotificationAlertSync(
        notifications = notifications,
        repos = repos,
        accountSource = account,
        preferences = preferences,
        notifier = notifier,
        permission = permission,
    )

    @Test
    fun firstSyncDoesNotPost() = runTest {
        repos.pages += ApiResult.Success(PagedItems(listOf(repo())))
        notifications.pages += ApiResult.Success(listOf(item("1", "event")))

        sync.sync()

        assertTrue(notifier.posted.isEmpty())
        assertTrue(preferences.memory().baselined)
        assertEquals(setOf("acme/demo/1"), preferences.memory().seenKeys)
    }

    @Test
    fun secondSyncPostsNewUnread() = runTest {
        preferences.saveMemory(AlertMemory(baselined = true, seenKeys = setOf("acme/demo/1")))
        repos.pages += ApiResult.Success(PagedItems(listOf(repo())))
        notifications.pages += ApiResult.Success(listOf(item("1", "event"), item("2", "referer")))

        sync.sync()

        assertEquals(listOf("2"), notifier.posted.map { it.id })
    }

    @Test
    fun disabledDoesNotFetch() = runTest {
        preferences.enabled.value = false

        sync.sync()

        assertTrue(repos.pages.isNotEmpty() || notifications.pages.isEmpty())
        assertEquals(0, repos.calls)
        assertTrue(notifier.posted.isEmpty())
    }

    @Test
    fun totalFailureDoesNotBaseline() = runTest {
        repos.pages += ApiResult.Success(PagedItems(listOf(repo())))
        notifications.pages += ApiResult.Failure(com.hfad.atomgit.data.remote.error.ApiError.Network)

        sync.sync()

        assertTrue(!preferences.memory().baselined)
        assertTrue(notifier.posted.isEmpty())
    }

    private fun repo() = RepoSummary(ownerPath = "acme", path = "demo", name = "demo")

    private fun item(id: String, type: String) = NotificationItem(
        id = id,
        owner = "acme",
        repo = "demo",
        content = "看一下",
        type = type,
        unread = true,
        updatedAt = null,
        updatedAtMillis = null,
        htmlUrl = null,
        actorLogin = null,
        actorName = null,
        actorAvatarUrl = null,
        target = NotificationTarget.Issue("acme", "demo", id.toInt()),
    )

    private class FakeNotificationRepository : NotificationRepository {
        val pages = ArrayDeque<ApiResult<List<NotificationItem>>>()

        override suspend fun listRepo(
            owner: String,
            repo: String,
            unread: Boolean,
            page: Int,
            perPage: Int,
        ): ApiResult<List<NotificationItem>> = pages.removeFirst()

        override suspend fun markRead(owner: String, repo: String, ids: List<String>) =
            ApiResult.Success(Unit)
    }

    private class FakeRepoRepository : RepoRepository {
        val pages = ArrayDeque<ApiResult<PagedItems<RepoSummary>>>()
        var calls = 0

        override suspend fun listMine(
            query: String,
            visibility: RepoVisibility,
            sort: RepoSort,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<RepoSummary>> {
            calls += 1
            return pages.removeFirst()
        }

        override suspend fun countMine(): Long? = null
    }

    private class FakeNotificationPreferences : NotificationPreferencesRepository {
        override val enabled = MutableStateFlow(true)
        private var stored = AlertMemory()

        override suspend fun isEnabled(): Boolean = enabled.value

        override suspend fun setEnabled(enabled: Boolean) {
            this.enabled.value = enabled
        }

        override suspend fun memory(): AlertMemory = stored

        override suspend fun saveMemory(memory: AlertMemory) {
            stored = memory
        }

        override suspend fun clearSeen() {
            stored = AlertMemory()
        }

        override suspend fun selectedProjects(): Set<String> = emptySet()

        override suspend fun saveSelectedProjects(keys: Set<String>) = Unit

        override suspend fun clearSelectedProjects() = Unit
    }

    private class FakeSystemNotifier : SystemNotifier {
        val posted = mutableListOf<NotificationItem>()

        override fun post(items: List<NotificationItem>) {
            posted += items
        }
    }
}
