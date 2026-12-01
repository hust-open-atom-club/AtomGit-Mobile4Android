package com.hfad.atomgit.ui.feed

import androidx.lifecycle.SavedStateHandle
import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.FeedEvent
import com.hfad.atomgit.data.model.FeedPullRef
import com.hfad.atomgit.data.model.FeedPullSummary
import com.hfad.atomgit.data.model.RepoFeedPage
import com.hfad.atomgit.data.model.UserFeedPage
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.FeedRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class FeedViewModelTest {
    @get:Rule val mainDispatcher = MainDispatcherRule()
    private val repository = FakeFeedRepository()
    private val savedState = SavedStateHandle()
    private fun start() = FeedViewModel(repository, savedState).also { it.start() }

    @Test
    fun visiblePullMetadataIsLoadedOnceWithoutChangingFeedPagination() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
        val summary = FeedPullSummary("merged", "feature/feed", "main")
        repository.pullLoader = { summary }
        val vm = start()
        val before = vm.state.value.feed
        val pull = FeedPullRef("alice", "demo", 1)

        vm.loadPullSummary(pull)
        vm.loadPullSummary(pull)

        assertEquals(listOf(pull), repository.pullRequests)
        assertEquals(summary, vm.pullSummaries.value[pull])
        assertEquals(before, vm.state.value.feed)
    }

    @Test
    fun missingPullMetadataIsCachedUntilRefreshWithoutFailingTheFeed() = runTest {
        val vm = start()
        val pull = FeedPullRef("alice", "demo", 1)
        vm.loadPullSummary(pull)
        vm.loadPullSummary(pull)
        assertEquals(1, repository.pullRequests.size)
        assertNull(vm.state.value.feed.error)
        assertTrue(vm.pullSummaries.value.containsKey(pull))

        val summary = FeedPullSummary("open", "feature/feed", "main")
        repository.pullLoader = { summary }
        vm.refresh()
        vm.loadPullSummary(pull)
        assertEquals(2, repository.pullRequests.size)
        assertEquals(summary, vm.pullSummaries.value[pull])
    }

    @Test
    fun refreshDiscardsLatePullMetadataFromCancelledRequests() = runTest {
        var pending: Continuation<FeedPullSummary?>? = null
        repository.pullLoader = { suspendCoroutine { pending = it } }
        val vm = start()
        val pull = FeedPullRef("alice", "demo", 1)
        vm.loadPullSummary(pull)
        vm.refresh()
        val fresh = FeedPullSummary("merged", "fresh", "main")
        repository.pullLoader = { fresh }
        vm.loadPullSummary(pull)
        pending!!.resume(FeedPullSummary("open", "old", "main"))

        assertEquals(fresh, vm.pullSummaries.value[pull])
    }

    @Test
    fun pullMetadataRequestsAreLimitedToTwoAtATime() = runTest {
        val pending = mutableMapOf<FeedPullRef, Continuation<FeedPullSummary?>>()
        repository.pullLoader = { pull -> suspendCoroutine { pending[pull] = it } }
        val vm = start()
        val pulls = (1..3).map { FeedPullRef("alice", "demo", it) }
        pulls.forEach(vm::loadPullSummary)
        assertEquals(pulls.take(2), repository.pullRequests)
        pending.getValue(pulls[0]).resume(null)
        assertEquals(pulls, repository.pullRequests)
        pending.getValue(pulls[1]).resume(null)
        pending.getValue(pulls[2]).resume(null)
    }

    @Test
    fun startOnceSortsAndDeduplicatesThenUsesCursor() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1), feedEvent(2), feedEvent(1)), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2), feedEvent(3)), null))
        val vm = start()
        vm.start()
        assertEquals(listOf(feedEvent(2), feedEvent(1)), vm.state.value.feed.items)
        vm.loadMore()
        vm.loadMore()
        assertEquals(listOf(null, "next"), repository.cursors)
        assertEquals(listOf(feedEvent(3), feedEvent(2), feedEvent(1)), vm.state.value.feed.items)
        assertTrue(vm.state.value.feed.endReached)
    }

    @Test
    fun simultaneousActivitiesKeepDifferentAuthorsAndTargetsAcrossOverlappingPages() = runTest {
        val issue = feedEvent().copy(
            actionName = "opened", noteId = null, noteableType = "Issue", noteableIid = 1,
            actionUrl = "https://atomgit.com/alice/demo/issues/1",
        )
        val otherAuthor = issue.copy(authorUsername = "bob")
        val otherIssue = issue.copy(noteableIid = 2, actionUrl = "https://atomgit.com/alice/demo/issues/2")
        val pull = issue.copy(noteableType = "MergeRequest", actionUrl = "https://atomgit.com/alice/demo/pulls/1")
        repository.mine += ApiResult.Success(UserFeedPage(listOf(issue, otherAuthor), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(issue, otherIssue, pull, otherAuthor), null))

        val vm = start()
        vm.loadMore()

        val items = vm.state.value.feed.items
        assertEquals(listOf(issue, otherAuthor, otherIssue, pull), items)
        assertEquals(items.size, items.map { it.dedupeKey }.distinct().size)
    }

    @Test
    fun projectPushesAtSameTimeKeepDifferentBranchesAndCommits() = runTest {
        val push = feedEvent().copy(
            action = 5, actionName = "pushed to", noteId = null, title = null,
            ref = "main", commitTitle = "首次提交",
        )
        val otherBranch = push.copy(ref = "feature")
        val otherCommit = push.copy(commitTitle = "修复问题")
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(push, otherBranch), true))
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(otherBranch, otherCommit, push), false))

        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        vm.loadMore()

        assertEquals(listOf(push, otherBranch, otherCommit), vm.state.value.feed.items)
        assertEquals(listOf(1, 2), repository.pageNumbers)
    }

    @Test
    fun activitiesWithoutIdsUseProjectActionAndContentToAvoidFalseDuplicates() = runTest {
        val event = feedEvent().copy(
            projectId = null, action = null, actionName = "created", noteId = null,
            projectUrl = null, title = "活动", noteBody = "正文",
        )
        val differentEvents = listOf(
            event,
            event.copy(projectName = "alice/other"),
            event.copy(actionName = "closed"),
            event.copy(title = "另一个活动"),
            event.copy(noteBody = "另一段正文"),
            event.copy(title = "活动|正文", noteBody = "补充"),
            event.copy(title = "活动", noteBody = "正文|补充"),
        )
        repository.mine += ApiResult.Success(UserFeedPage(differentEvents + differentEvents, null))

        assertEquals(differentEvents, start().state.value.feed.items)
    }

    @Test
    fun repeatedCommentWithSameIdIsDeduplicatedAfterContentAndProfileChanges() = runTest {
        val comment = feedEvent().copy(noteBody = "原评论")
        val updated = comment.copy(
            title = "修改后的标题", noteBody = "编辑后的评论",
            authorName = "新昵称", authorAvatarUrl = "https://example.com/new-avatar.png",
        )
        repository.mine += ApiResult.Success(UserFeedPage(listOf(comment), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(updated), null))

        val vm = start()
        vm.loadMore()

        assertEquals(listOf(comment), vm.state.value.feed.items)
    }

    @Test
    fun recreationReloadsSavedPagesThenContinuesFromRestoredCursor() = runTest {
        repeat(2) {
            repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "first"))
            repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), "second"))
            repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(3)), "third"))
        }
        val original = start()
        repeat(2) { original.loadMore() }

        val restored = FeedViewModel(repository, savedCopy()).also { it.start() }

        assertEquals(original.state.value.feed.items, restored.state.value.feed.items)
        assertEquals(3, restored.state.value.feed.page)
        assertFalse(restored.state.value.feed.isRestoring)
        assertEquals(listOf(null, "first", "second", null, "first", "second"), repository.cursors)
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(4)), null))
        restored.loadMore()
        assertEquals("third", repository.cursors.last())
        assertEquals(4, restored.state.value.feed.items.size)
    }

    @Test
    fun recreationRestoresVisitedSourcesWithIndependentPageCounts() = runTest {
        repeat(2) {
            repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
            repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null))
            repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(3)), true))
            repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(4)), true))
            repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(5)), false))
        }
        val original = start()
        original.loadMore()
        original.selectProject(FeedProject("alice", "demo"))
        repeat(2) { original.loadMore() }
        original.selectSource(FeedSource.Mine)

        val restored = FeedViewModel(repository, savedCopy()).also { it.start() }
        assertEquals(listOf(feedEvent(2), feedEvent(1)), restored.state.value.feed.items)
        restored.selectSource(FeedSource.Project)
        assertEquals(FeedProject("alice", "demo"), restored.state.value.project)
        assertEquals(listOf(feedEvent(5), feedEvent(4), feedEvent(3)), restored.state.value.feed.items)
        assertEquals(listOf(1, 2, 3, 1, 2, 3), repository.pageNumbers)
        restored.selectSource(FeedSource.Mine)
        assertEquals(listOf(null, "next", null, "next"), repository.cursors)
    }

    @Test
    fun failedRestoreRetainsPagesAndRetriesWithoutRestartingFirstPage() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "first"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), "second"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(3)), null))
        val original = start()
        repeat(2) { original.loadMore() }
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "first"))
        repository.mine += ApiResult.Failure(ApiError.Network)
        val restored = FeedViewModel(repository, savedCopy()).also { it.start() }

        assertEquals(listOf(feedEvent(1)), restored.state.value.feed.items)
        assertEquals(ApiError.Network, restored.state.value.feed.error)
        assertTrue(restored.state.value.feed.isRestoring)
        assertFalse(restored.state.value.feed.isLoadingMore)
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), "second"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(3)), null))
        restored.retry()

        assertEquals(original.state.value.feed.items, restored.state.value.feed.items)
        assertFalse(restored.state.value.feed.isRestoring)
        assertEquals(listOf(null, "first", "second", null, "first", "first", "second"), repository.cursors)
    }

    @Test
    fun failedFirstRestorePageCanRetryAndRecoverAllSavedPages() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null))
        val original = start()
        original.loadMore()
        repository.mine += ApiResult.Failure(ApiError.Network)
        val restored = FeedViewModel(repository, savedCopy()).also { it.start() }
        assertFalse(restored.state.value.feed.loaded)
        assertTrue(restored.state.value.feed.isRestoring)

        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null))
        restored.retry()

        assertEquals(original.state.value.feed.items, restored.state.value.feed.items)
        assertEquals(listOf(null, "next", null, null, "next"), repository.cursors)
        assertFalse(restored.state.value.feed.isRestoring)
    }

    @Test
    fun restorationStopsAtNewEndAndSavesShorterPageCount() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "first"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), "second"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(3)), null))
        val original = start()
        repeat(2) { original.loadMore() }
        val restoredState = savedCopy()
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), null))
        val restored = FeedViewModel(repository, restoredState).also { it.start() }
        assertTrue(restored.state.value.feed.endReached)
        assertFalse(restored.state.value.feed.isRestoring)

        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "new-next"))
        val recreated = FeedViewModel(repository, savedCopy(restoredState)).also { it.start() }
        assertEquals(1, recreated.state.value.feed.page)
        assertFalse(recreated.state.value.feed.isRestoring)
        assertEquals(listOf(null, "first", "second", null, null), repository.cursors)
    }

    @Test
    fun refreshCancelsPendingRestorationAndDiscardsLatePage() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null))
        val original = start()
        original.loadMore()
        var pending: Continuation<ApiResult<UserFeedPage>>? = null
        repository.mineLoader = {
            if (repository.cursors.last() == null) {
                ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "next"))
            } else suspendCoroutine<ApiResult<UserFeedPage>> { pending = it }
        }
        val restored = FeedViewModel(repository, savedCopy()).also { it.start() }
        assertTrue(restored.state.value.feed.isRestoring)

        repository.mineLoader = null
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(3)), "fresh"))
        restored.refresh()
        pending!!.resume(ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null)))

        assertEquals(listOf(feedEvent(3)), restored.state.value.feed.items)
        assertFalse(restored.state.value.feed.isRestoring)
        assertEquals("fresh", restored.state.value.feed.next)
    }

    @Test
    fun failedAppendKeepsItemsAndRetriesSameCursor() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "cursor"))
        repository.mine += ApiResult.Failure(ApiError.Network)
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), null))
        val vm = start()
        vm.loadMore()
        vm.loadMore()
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
        assertEquals(ApiError.Network, vm.state.value.feed.error)
        vm.retry()
        assertEquals(listOf(null, "cursor", "cursor"), repository.cursors)
        assertEquals(2, vm.state.value.feed.items.size)
    }

    @Test
    fun failedRefreshRetainsDataAndRetriesFirstPageEvenAtEnd() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), null))
        repository.mine += ApiResult.Failure(ApiError.Network)
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(2)), "fresh"))
        val vm = start()
        val syncTime = vm.state.value.feed.syncedAt
        vm.refresh()
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
        assertEquals(syncTime, vm.state.value.feed.syncedAt)
        vm.retry()
        assertEquals(listOf(null, null, null), repository.cursors)
        assertEquals(listOf(feedEvent(2)), vm.state.value.feed.items)
        assertFalse(vm.state.value.feed.endReached)
    }

    @Test
    fun projectUsesPageNumbersAndCachedSourcesKeepIndependentState() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "mine-next"))
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(2)), true))
        repository.projects += ApiResult.Failure(ApiError.Forbidden)
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(3)), false))
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        vm.loadMore()
        assertEquals(ApiError.Forbidden, vm.state.value.feed.error)
        vm.selectProject(null)
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
        assertNull(vm.state.value.feed.error)
        assertEquals("mine-next", vm.state.value.feed.next)
        vm.selectProject(FeedProject("alice", "demo"))
        vm.retry()
        assertEquals(listOf(1, 2, 2), repository.pageNumbers)
        assertEquals(1, repository.cursors.size)
        assertTrue(vm.state.value.feed.endReached)
        assertEquals(2, vm.state.value.feed.items.size)
    }

    @Test
    fun restoredSourceLoadsProjectAndMineSelectionClearsSavedSource() = runTest {
        savedState["feed.owner"] = "alice"
        savedState["feed.repo"] = "demo"
        val vm = start()
        assertEquals(FeedProject("alice", "demo"), vm.state.value.project)
        assertEquals(listOf(1), repository.pageNumbers)
        assertTrue(repository.cursors.isEmpty())
        vm.selectProject(null)
        assertNull(savedState.get<String>("feed.owner"))
        assertNull(FeedViewModel(repository, savedState).state.value.project)
    }

    @Test
    fun lateResponseFromCancelledSourceCannotOverwriteSelection() = runTest {
        var pending: Continuation<ApiResult<UserFeedPage>>? = null
        repository.mineLoader = { suspendCoroutine { pending = it } }
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        pending!!.resume(ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "old")))
        assertEquals(FeedProject("alice", "demo"), vm.state.value.project)
        assertTrue(vm.state.value.feed.items.isEmpty())
        assertFalse(vm.state.value.feed.isLoading)
    }

    @Test
    fun returningToInterruptedInitialLoadRetriesIt() = runTest {
        repository.mineLoader = { suspendCoroutine { } }
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        repository.mineLoader = null
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), null))
        vm.selectProject(null)
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
        assertFalse(vm.state.value.feed.isLoading)
    }

    @Test
    fun repeatedCursorStopsFurtherRequests() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "same"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "same"))
        val vm = start()
        vm.loadMore()
        vm.loadMore()
        assertEquals(2, repository.cursors.size)
        assertTrue(vm.state.value.feed.endReached)
    }

    @Test
    fun emptyPageWithNewCursorStillAllowsContinuing() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(emptyList(), "next"))
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), null))
        val vm = start()
        assertFalse(vm.state.value.feed.endReached)
        vm.loadMore()
        assertEquals(listOf(null, "next"), repository.cursors)
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
    }

    @Test
    fun unselectedProjectTabDoesNotFetchMineAndRestoresAfterRecreation() = runTest {
        val vm = start()
        vm.selectSource(FeedSource.Project)
        vm.refresh()
        vm.retry()
        vm.loadMore()
        assertEquals(FeedSource.Project, vm.state.value.source)
        assertTrue(vm.state.value.needsProject)
        assertFalse(vm.state.value.feed.isLoading)
        assertEquals(1, repository.cursors.size)
        assertTrue(repository.pageNumbers.isEmpty())

        val restored = start()
        assertTrue(restored.state.value.needsProject)
        assertEquals(1, repository.cursors.size)
        restored.selectSource(FeedSource.Mine)
        assertEquals(FeedSource.Mine, restored.state.value.source)
        assertFalse(restored.state.value.needsProject)
        assertEquals(2, repository.cursors.size)
    }

    @Test
    fun projectTabRestoresChosenRepositoryAndItsCachedPagination() = runTest {
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(2)), true))
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(3)), false))
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        vm.selectSource(FeedSource.Mine)
        vm.selectSource(FeedSource.Project)
        assertEquals(FeedProject("alice", "demo"), vm.state.value.project)
        assertEquals(listOf(feedEvent(2)), vm.state.value.feed.items)
        assertEquals(listOf(1), repository.pageNumbers)
        vm.loadMore()
        assertEquals(listOf(1, 2), repository.pageNumbers)
        assertTrue(vm.state.value.feed.endReached)
    }

    @Test
    fun previousProjectSurvivesRecreationWhileMineIsSelected() = runTest {
        savedState["feed.owner"] = "alice"
        savedState["feed.repo"] = "demo"
        val vm = start()
        vm.selectSource(FeedSource.Mine)
        val restored = start()
        assertEquals(FeedSource.Mine, restored.state.value.source)
        restored.selectSource(FeedSource.Project)
        assertEquals(FeedProject("alice", "demo"), restored.state.value.project)
        assertFalse(restored.state.value.needsProject)
    }

    @Test
    fun clearingProjectRemovesSavedSelectionAndPreservesMine() = runTest {
        repository.mine += ApiResult.Success(UserFeedPage(listOf(feedEvent(1)), "mine-next"))
        repository.projects += ApiResult.Success(RepoFeedPage(listOf(feedEvent(2)), true))
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        vm.clearProject()
        vm.clearProject()

        assertEquals(FeedSource.Project, vm.state.value.source)
        assertTrue(vm.state.value.needsProject)
        assertTrue(vm.state.value.feed.items.isEmpty())
        assertNull(savedState.get<String>("feed.owner"))
        assertNull(savedState.get<String>("feed.repo"))
        assertNull(savedState.get<String>("feed.lastOwner"))
        assertNull(savedState.get<String>("feed.lastRepo"))
        vm.refresh()
        vm.retry()
        vm.loadMore()
        assertEquals(listOf(1), repository.pageNumbers)

        vm.selectSource(FeedSource.Mine)
        assertEquals(listOf(feedEvent(1)), vm.state.value.feed.items)
        assertEquals("mine-next", vm.state.value.feed.next)
        vm.selectSource(FeedSource.Project)
        assertTrue(vm.state.value.needsProject)
        assertTrue(start().state.value.needsProject)
        assertEquals(listOf(1), repository.pageNumbers)
    }

    @Test
    fun clearingProjectCancelsPendingLoadAndDiscardsLateResponse() = runTest {
        var pending: Continuation<ApiResult<RepoFeedPage>>? = null
        repository.projectLoader = { suspendCoroutine { pending = it } }
        val vm = start()
        vm.selectProject(FeedProject("alice", "demo"))
        assertTrue(vm.state.value.feed.isLoading)
        vm.clearProject()
        pending!!.resume(ApiResult.Success(RepoFeedPage(listOf(feedEvent(2)), true)))

        assertTrue(vm.state.value.needsProject)
        assertFalse(vm.state.value.feed.isLoading)
        assertTrue(vm.state.value.feed.items.isEmpty())
        assertNull(vm.state.value.feed.error)
    }

    private fun savedCopy(handle: SavedStateHandle = savedState) = SavedStateHandle(
        handle.keys().associateWith { handle.get<Any?>(it) },
    )

    private class FakeFeedRepository : FeedRepository {
        val mine = ArrayDeque<ApiResult<UserFeedPage>>()
        val projects = ArrayDeque<ApiResult<RepoFeedPage>>()
        val cursors = mutableListOf<String?>()
        val pageNumbers = mutableListOf<Int>()
        var mineLoader: (suspend () -> ApiResult<UserFeedPage>)? = null
        var projectLoader: (suspend () -> ApiResult<RepoFeedPage>)? = null
        val pullRequests = mutableListOf<FeedPullRef>()
        var pullLoader: suspend (FeedPullRef) -> FeedPullSummary? = { null }

        override suspend fun getPullSummary(pull: FeedPullRef): FeedPullSummary? {
            pullRequests += pull
            return pullLoader(pull)
        }

        override suspend fun listMyEvents(next: String?): ApiResult<UserFeedPage> {
            cursors += next
            return mineLoader?.invoke() ?: if (mine.isEmpty()) {
                ApiResult.Success(UserFeedPage(emptyList(), null))
            } else mine.removeFirst()
        }

        override suspend fun listRepoEvents(owner: String, repo: String, page: Int, perPage: Int): ApiResult<RepoFeedPage> {
            assertEquals("alice", owner)
            assertEquals("demo", repo)
            assertEquals(20, perPage)
            pageNumbers += page
            return projectLoader?.invoke() ?: if (projects.isEmpty()) {
                ApiResult.Success(RepoFeedPage(emptyList(), false))
            } else projects.removeFirst()
        }
    }
}

internal fun feedEvent(id: Int = 1) = FeedEvent(
    accountId = "acct",
    action = 1,
    actionName = "commented",
    createdAt = "2026-11-26T12:00:${id.toString().padStart(2, '0')}.000Z",
    projectId = 1,
    projectName = "alice/demo",
    title = "活动 $id",
    authorUsername = "alice",
    noteId = id.toLong(),
    noteableType = null,
    noteableIid = null,
    actionUrl = null,
    projectUrl = "https://atomgit.com/alice/demo",
)
