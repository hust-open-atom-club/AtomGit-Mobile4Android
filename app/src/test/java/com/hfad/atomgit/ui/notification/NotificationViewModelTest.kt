package com.hfad.atomgit.ui.notification

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.alert.AlertMemory
import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.RepoSort
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.model.RepoVisibility
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.NotificationRepository
import com.hfad.atomgit.data.repository.RepoRepository
import com.hfad.atomgit.data.repository.mapping.parseNotificationTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val notifications = FakeNotificationRepository()
    private val repos = FakeRepoRepository(
        listOf(
            RepoSummary(ownerPath = "acme", path = "demo", name = "demo"),
            RepoSummary(ownerPath = "acme", path = "other", name = "other"),
        ),
    )
    private val preferences = FakeNotificationPreferences(
        selected = setOf("acme/demo", "acme/other"),
    )

    @Test
    fun startLoadsAllFromEachRepoAndGroupsSameIssue() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30), issue("n2", 30, millis = 2_000))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()

        val state = viewModel.state.value
        assertEquals(listOf("acme/demo|issue|30", "acme/other|issue|4"), state.threads.map { it.key }.sorted())
        val grouped = state.threads.first { it.key == "acme/demo|issue|30" }
        assertEquals(2, grouped.count)
        assertEquals(listOf("n1", "n2"), grouped.unreadIds.sorted())
        assertEquals(2, notifications.calls.size)
        assertTrue(notifications.calls.all { !it.unread && it.page == 1 })
    }

    @Test
    fun partialFailureKeepsSuccessfulRepo() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Failure(ApiError.Network))

        val viewModel = viewModel()
        viewModel.start()

        val state = viewModel.state.value
        assertEquals(listOf("acme/demo|issue|30"), state.threads.map { it.key })
        assertEquals(listOf("acme/other"), state.partialFailures.map { it.source })
        assertNull(state.error)
    }

    @Test
    fun inboxShowsOnlyUnreadUntilReadFilterSelected() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(
                listOf(
                    issue("n1", 30, unread = true),
                    issue("n9", 9, unread = false),
                ),
            ),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        assertEquals(listOf(30), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })

        val calls = notifications.calls.size
        viewModel.selectKind(NotificationKindFilter.Read)

        assertEquals(calls, notifications.calls.size)
        assertEquals(NotificationKindFilter.Read, viewModel.state.value.kindFilter)
        assertEquals(listOf(9), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
        assertTrue(viewModel.state.value.hasActiveFilter)
    }

    @Test
    fun kindFilterDoesNotRefetch() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, type = "event"), issue("n2", 8, type = "referer"))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val calls = notifications.calls.size
        viewModel.selectKind(NotificationKindFilter.Mention)

        assertEquals(calls, notifications.calls.size)
        assertEquals(listOf(8), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
    }

    @Test
    fun clearFiltersDropsEveryFilterWithoutRefetch() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30, type = "event"))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val calls = notifications.calls.size
        viewModel.toggleImportant()
        viewModel.selectKind(NotificationKindFilter.Event)
        viewModel.clearFilters()

        val state = viewModel.state.value
        assertEquals(false, state.importantOnly)
        assertEquals(NotificationKindFilter.All, state.kindFilter)
        assertEquals(false, state.hasActiveFilter)
        assertEquals(calls, notifications.calls.size)
    }

    @Test
    fun importantToggleKeepsMentionsWithoutRefetch() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, type = "event"), issue("n2", 8, type = "referer"))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val calls = notifications.calls.size
        viewModel.toggleImportant()

        assertEquals(calls, notifications.calls.size)
        assertTrue(viewModel.state.value.importantOnly)
        assertEquals(listOf(8), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
    }

    @Test
    fun markReadDropsThreadFromInbox() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val thread = viewModel.state.value.threads.single()
        viewModel.markRead(thread)

        assertEquals(listOf("n1"), notifications.marks.single().ids)
        assertTrue(viewModel.state.value.threads.isEmpty())
    }

    @Test
    fun markReadFailureKeepsThreadAndExplains() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))
        notifications.markResult = ApiResult.Failure(ApiError.Network)

        val viewModel = viewModel()
        viewModel.start()
        viewModel.markRead(viewModel.state.value.threads.single())

        assertTrue(viewModel.state.value.threads.single().unread)
        assertEquals("标为已读失败，仍保留为未读", viewModel.state.value.notice)
    }

    @Test
    fun markUnreadRestoresUnreadLocallyOnReadFilter() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, unread = false))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.selectKind(NotificationKindFilter.Read)
        assertFalse(viewModel.state.value.threads.single().unread)
        viewModel.markUnread(viewModel.state.value.threads.single())

        assertTrue(viewModel.state.value.threads.isEmpty())
        viewModel.selectKind(NotificationKindFilter.All)
        assertTrue(viewModel.state.value.threads.single().unread)
        assertTrue(notifications.marks.isEmpty())
    }

    @Test
    fun longPressStartsSelectionAndToggleChangesIt() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30), issue("n2", 8))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val keys = viewModel.state.value.threads.map { it.key }
        viewModel.startSelection(keys.first())

        assertEquals(setOf(keys.first()), viewModel.state.value.selectedThreadKeys)
        viewModel.toggleSelected(keys.last())
        assertEquals(keys.toSet(), viewModel.state.value.selectedThreadKeys)
        viewModel.toggleSelected(keys.first())
        assertEquals(setOf(keys.last()), viewModel.state.value.selectedThreadKeys)
        viewModel.exitSelection()
        assertNull(viewModel.state.value.selectedThreadKeys)
        assertTrue(notifications.marks.isEmpty())
    }

    @Test
    fun selectAllThenAgainClearsChecksButStaysInMode() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30), issue("n2", 8))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val keys = viewModel.state.value.threads.map { it.key }.toSet()
        viewModel.startSelection(keys.first())
        viewModel.toggleSelectAll()
        assertEquals(keys, viewModel.state.value.selectedThreadKeys)
        viewModel.toggleSelectAll()
        assertEquals(emptySet<String>(), viewModel.state.value.selectedThreadKeys)
    }

    @Test
    fun changingFilterExitsSelection() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30, type = "event"))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.startSelection(viewModel.state.value.threads.single().key)
        viewModel.selectKind(NotificationKindFilter.Event)

        assertNull(viewModel.state.value.selectedThreadKeys)
    }

    @Test
    fun markSelectedReadGroupsIdsByRepoAndClearsSelection() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30), issue("n2", 8))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()
        val first = viewModel.state.value.threads.first().key
        viewModel.startSelection(first)
        viewModel.toggleSelectAll()
        viewModel.markSelectedRead()

        assertEquals(setOf("demo", "other"), notifications.marks.map { it.repo }.toSet())
        assertEquals(setOf("n1", "n2"), notifications.marks.first { it.repo == "demo" }.ids.toSet())
        assertEquals(listOf("n3"), notifications.marks.first { it.repo == "other" }.ids)
        assertTrue(viewModel.state.value.threads.isEmpty())
        assertNull(viewModel.state.value.selectedThreadKeys)
    }

    @Test
    fun markSelectedReadKeepsFailedRepoSelected() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))
        notifications.failingRepos = setOf("acme/other")

        val viewModel = viewModel()
        viewModel.start()
        viewModel.startSelection(viewModel.state.value.threads.first().key)
        viewModel.toggleSelectAll()
        viewModel.markSelectedRead()

        assertEquals(setOf("acme/other|issue|4"), viewModel.state.value.selectedThreadKeys)
        assertEquals(listOf(4), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
        assertEquals("有 1 个仓库标为已读失败", viewModel.state.value.notice)
        assertFalse(viewModel.state.value.selectionBusy)
    }

    @Test
    fun markSelectedUnreadIsLocalAndDropsReadFilter() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, unread = false), issue("n2", 8, unread = false))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.selectKind(NotificationKindFilter.Read)
        viewModel.startSelection(viewModel.state.value.threads.first().key)
        viewModel.toggleSelectAll()
        viewModel.markSelectedUnread()

        assertTrue(viewModel.state.value.threads.isEmpty())
        assertNull(viewModel.state.value.selectedThreadKeys)
        assertTrue(notifications.marks.isEmpty())
        viewModel.selectKind(NotificationKindFilter.All)
        assertEquals(setOf(30, 8), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number }.toSet())
        assertTrue(viewModel.state.value.threads.all { it.unread })
    }

    @Test
    fun markAllReadMarksLoadedUnreadAndLeavesAlreadyRead() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30), issue("n2", 8, unread = false))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.markAllRead()

        assertEquals(setOf("demo", "other"), notifications.marks.map { it.repo }.toSet())
        assertEquals(listOf("n1"), notifications.marks.first { it.repo == "demo" }.ids)
        assertEquals(listOf("n3"), notifications.marks.first { it.repo == "other" }.ids)
        assertTrue(viewModel.state.value.threads.isEmpty())
        assertFalse(viewModel.state.value.markingAllRead)
        viewModel.selectKind(NotificationKindFilter.Read)
        assertEquals(setOf(30, 8, 4), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number }.toSet())
    }

    @Test
    fun markAllReadCollectsLaterPagesBeforeSubmitting() = runTest {
        val firstPage = (1..20).map { issue("n$it", it) }
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(firstPage))
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n21", 21))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        assertEquals(20, viewModel.state.value.threads.size)
        viewModel.markAllRead()

        assertEquals(listOf(1, 2), notifications.calls.filter { it.repo == "demo" }.map { it.page })
        assertEquals((1..21).map { "n$it" }.toSet(), notifications.marks.single().ids.toSet())
        assertTrue(viewModel.state.value.threads.isEmpty())
    }

    @Test
    fun markAllReadDoesNotSubmitRepoItCouldNotFinishReading() = runTest {
        val firstPage = (1..20).map { issue("n$it", it) }
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(firstPage))
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Failure(ApiError.Network))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.markAllRead()

        assertTrue(notifications.marks.isEmpty())
        assertEquals(20, viewModel.state.value.threads.size)
        assertEquals("有 1 个仓库没能标为已读", viewModel.state.value.notice)
        assertFalse(viewModel.state.value.markingAllRead)
    }

    @Test
    fun markAllReadKeepsRepoWhoseSubmitFailed() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))
        notifications.failingRepos = setOf("acme/other")

        val viewModel = viewModel()
        viewModel.start()
        viewModel.markAllRead()

        assertEquals(listOf(4), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
        assertEquals("有 1 个仓库没能标为已读", viewModel.state.value.notice)
    }

    @Test
    fun markAllReadStaysInsideSelectedProjectsAndKindFilters() = runTest {
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, type = "event"), issue("n2", 8, type = "referer"))),
        )
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()
        notifications.enqueue(
            "acme",
            "demo",
            unread = false,
            ApiResult.Success(listOf(issue("n1", 30, type = "event"), issue("n2", 8, type = "referer"))),
        )
        viewModel.confirmProjects(setOf("acme/demo"))
        viewModel.toggleImportant()
        viewModel.markAllRead()

        assertEquals(listOf("n2"), notifications.marks.single().ids)
        assertEquals("demo", notifications.marks.single().repo)
        viewModel.clearFilters()
        assertEquals(setOf(30), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number }.toSet())
    }

    @Test
    fun markAllReadOnReadFilterDoesNothing() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30, unread = false))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.selectKind(NotificationKindFilter.Read)
        viewModel.markAllRead()

        assertTrue(notifications.marks.isEmpty())
        assertEquals(listOf(30), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
    }

    @Test
    fun toggleReadMarksReadAndLeavesInbox() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.toggleRead(viewModel.state.value.threads.single())
        assertTrue(viewModel.state.value.threads.isEmpty())
    }

    @Test
    fun startWithoutSelectionDoesNotFetchNotifications() = runTest {
        preferences.selected = emptySet()
        val viewModel = viewModel()
        viewModel.start()

        val state = viewModel.state.value
        assertTrue(state.needsProjectSelection)
        assertTrue(state.threads.isEmpty())
        assertTrue(notifications.calls.isEmpty())
        assertEquals(0, repos.calls)
    }

    @Test
    fun confirmProjectsFetchesOnlySelectedRepos() = runTest {
        preferences.selected = emptySet()
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()
        viewModel.confirmProjects(setOf("acme/demo"))

        assertEquals(listOf("acme/demo"), notifications.calls.map { "${it.owner}/${it.repo}" })
        assertEquals(listOf("acme/demo|issue|30"), viewModel.state.value.threads.map { it.key })
        assertEquals(setOf("acme/demo"), viewModel.state.value.selectedProjects.map { it.key }.toSet())
        assertEquals(setOf("acme/demo"), preferences.selected)
        assertFalse(viewModel.state.value.needsProjectSelection)
    }

    @Test
    fun confirmProjectsCapsSelectionAtEight() = runTest {
        preferences.selected = emptySet()
        val keys = (1..9).map { "acme/repo$it" }.toSet()
        val viewModel = viewModel()
        viewModel.start()
        viewModel.confirmProjects(keys)

        assertEquals(8, viewModel.state.value.selectedProjects.size)
        assertEquals(8, preferences.selected.size)
        assertEquals(8, notifications.calls.size)
    }

    @Test
    fun clearingProjectsReturnsToEmptyStateWithoutFetching() = runTest {
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n1", 30))))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        val calls = notifications.calls.size
        viewModel.confirmProjects(emptySet())

        assertTrue(viewModel.state.value.needsProjectSelection)
        assertTrue(viewModel.state.value.threads.isEmpty())
        assertEquals(calls, notifications.calls.size)
        assertTrue(preferences.selected.isEmpty())
    }

    @Test
    fun pickerRetryLoadsNextPageAfterLaterPageFails() = runTest {
        repos.enqueuePage(1, ApiResult.Success(PagedItems(repos.defaultRepos)))
        repos.enqueuePage(2, ApiResult.Failure(ApiError.Network))
        repos.enqueuePage(
            2,
            ApiResult.Success(PagedItems(listOf(RepoSummary(ownerPath = "acme", path = "third", name = "third")))),
        )

        val viewModel = viewModel()
        viewModel.start()
        viewModel.openProjectPicker()
        viewModel.loadMorePicker()

        val failed = viewModel.state.value.picker
        assertEquals(listOf("acme/demo", "acme/other"), failed?.items?.map { it.key })
        assertEquals(ApiError.Network, failed?.error)

        viewModel.retryPicker()

        val recovered = viewModel.state.value.picker
        assertEquals(listOf("acme/demo", "acme/other", "acme/third"), recovered?.items?.map { it.key })
        assertNull(recovered?.error)
    }

    @Test
    fun clearingProjectsCancelsMarkAllRead() = runTest {
        val firstPage = (1..20).map { issue("n$it", it) }
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(firstPage))
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(emptyList()))

        val viewModel = viewModel()
        viewModel.start()
        notifications.holdList = CompletableDeferred()
        notifications.enqueue("acme", "demo", unread = false, ApiResult.Success(listOf(issue("n21", 21))))
        viewModel.markAllRead()
        assertTrue(viewModel.state.value.markingAllRead)

        viewModel.confirmProjects(emptySet())
        notifications.holdList?.complete(Unit)

        assertTrue(viewModel.state.value.needsProjectSelection)
        assertTrue(viewModel.state.value.threads.isEmpty())
        assertFalse(viewModel.state.value.markingAllRead)
        assertTrue(notifications.marks.isEmpty())
    }

    @Test
    fun savedProjectsAreRestoredOnStart() = runTest {
        preferences.selected = setOf("acme/other")
        notifications.enqueue("acme", "other", unread = false, ApiResult.Success(listOf(issue("n3", 4, repo = "other"))))

        val viewModel = viewModel()
        viewModel.start()

        assertEquals(listOf("acme/other"), notifications.calls.map { "${it.owner}/${it.repo}" })
        assertEquals(listOf(4), viewModel.state.value.threads.map { (it.target as NotificationTarget.Issue).number })
    }

    @Test
    fun formatNotificationAge_usesHourBucket() {
        val raw = "2026-11-23T04:00:00Z"
        val now = parseNotificationTime(raw)!! + 2 * 60 * 60 * 1000
        assertEquals("2 小时", formatNotificationAge(raw, now))
    }

    private fun viewModel() = NotificationViewModel(notifications, repos, preferences)

    private fun issue(
        id: String,
        number: Int,
        repo: String = "demo",
        type: String = "event",
        unread: Boolean = true,
        millis: Long = 1_000L,
    ) = NotificationItem(
        id = id,
        owner = "acme",
        repo = repo,
        content = "title $number",
        type = type,
        unread = unread,
        updatedAt = "2026-11-23T06:00:00Z",
        updatedAtMillis = millis,
        htmlUrl = null,
        actorLogin = "larkz-hh",
        actorName = null,
        actorAvatarUrl = null,
        target = NotificationTarget.Issue("acme", repo, number),
    )

    private class FakeRepoRepository(
        val defaultRepos: List<RepoSummary>,
    ) : RepoRepository {
        var calls: Int = 0
        private val pages = mutableMapOf<Int, ArrayDeque<ApiResult<PagedItems<RepoSummary>>>>()

        fun enqueuePage(page: Int, result: ApiResult<PagedItems<RepoSummary>>) {
            pages.getOrPut(page) { ArrayDeque() }.addLast(result)
        }

        override suspend fun listMine(
            query: String,
            visibility: RepoVisibility,
            sort: RepoSort,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<RepoSummary>> {
            calls += 1
            pages[page]?.removeFirstOrNull()?.let { return it }
            return ApiResult.Success(PagedItems(if (page == 1) defaultRepos else emptyList()))
        }

        override suspend fun countMine(): Long? = null
    }

    private class FakeNotificationPreferences(
        var selected: Set<String> = emptySet(),
    ) : NotificationPreferencesRepository {
        override val enabled = MutableStateFlow(false)
        private var memory = AlertMemory()

        override suspend fun isEnabled(): Boolean = enabled.value

        override suspend fun setEnabled(enabled: Boolean) {
            this.enabled.value = enabled
        }

        override suspend fun memory(): AlertMemory = memory

        override suspend fun saveMemory(memory: AlertMemory) {
            this.memory = memory
        }

        override suspend fun clearSeen() {
            memory = AlertMemory()
        }

        override suspend fun selectedProjects(): Set<String> = selected

        override suspend fun saveSelectedProjects(keys: Set<String>) {
            selected = keys
        }

        override suspend fun clearSelectedProjects() {
            selected = emptySet()
        }
    }

    private class FakeNotificationRepository : NotificationRepository {
        val calls = mutableListOf<ListCall>()
        val marks = mutableListOf<MarkCall>()
        var markResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var failingRepos: Set<String> = emptySet()
        var holdList: CompletableDeferred<Unit>? = null
        private val scripts = mutableMapOf<String, ArrayDeque<ApiResult<List<NotificationItem>>>>()

        fun enqueue(
            owner: String,
            repo: String,
            unread: Boolean,
            result: ApiResult<List<NotificationItem>>,
        ) {
            scripts.getOrPut("$owner/$repo/$unread") { ArrayDeque() }.addLast(result)
        }

        override suspend fun listRepo(
            owner: String,
            repo: String,
            unread: Boolean,
            page: Int,
            perPage: Int,
        ): ApiResult<List<NotificationItem>> {
            calls += ListCall(owner, repo, unread, page, perPage)
            holdList?.await()
            return scripts["$owner/$repo/$unread"]?.removeFirstOrNull() ?: ApiResult.Success(emptyList())
        }

        override suspend fun markRead(
            owner: String,
            repo: String,
            ids: List<String>,
        ): ApiResult<Unit> {
            marks += MarkCall(owner, repo, ids)
            if ("$owner/$repo" in failingRepos) return ApiResult.Failure(ApiError.Network)
            return markResult
        }
    }

    private data class ListCall(
        val owner: String,
        val repo: String,
        val unread: Boolean,
        val page: Int,
        val perPage: Int,
    )

    private data class MarkCall(
        val owner: String,
        val repo: String,
        val ids: List<String>,
    )
}
