package com.hfad.atomgit.ui.issue

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.IssueComment
import com.hfad.atomgit.data.model.IssueDetail
import com.hfad.atomgit.data.model.IssueSummary
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.IssueRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RepoIssuesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeIssueRepository()

    @Test
    fun startLoadsFirstPageWithDefaultFilter() = runTest {
        repository.pages += ApiResult.Success(listOf(issue(1), issue(2)))

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")

        val state = viewModel.state.value
        assertEquals(listOf(1, 2), state.items.map { it.number })
        assertEquals(IssueState.Open, state.filter)
        assertFalse(state.isLoading)
        assertEquals(Triple(IssueState.Open, 1, 30), repository.calls.single())
    }

    @Test
    fun selectingFilterReloadsFromFirstPage() = runTest {
        repository.pages += ApiResult.Success(listOf(issue(1)))
        repository.pages += ApiResult.Success(listOf(issue(3)))

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(IssueState.Closed)

        assertEquals(listOf(3), viewModel.state.value.items.map { it.number })
        assertEquals(IssueState.Closed, repository.calls.last().first)
        assertEquals(1, repository.calls.last().second)
    }

    @Test
    fun loadMoreAppendsWithoutDuplicates() = runTest {
        repository.pages += ApiResult.Success(listOf(issue(1)))
        repository.pages += ApiResult.Success(listOf(issue(1), issue(2)))

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(listOf(1, 2), viewModel.state.value.items.map { it.number })
    }

    @Test
    fun switchingFilterDropsPreviousItemsWhenTheNewRequestFails() = runTest {
        repository.pages += ApiResult.Success(listOf(issue(1)))
        repository.pages += ApiResult.Failure(ApiError.Network)

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(IssueState.Closed)

        val state = viewModel.state.value
        assertEquals(IssueState.Closed, state.filter)
        assertEquals(ApiError.Network, state.error)
        assertEquals(emptyList<Int>(), state.items.map { it.number })
    }

    @Test
    fun retryAfterFailedRefreshRequestsFirstPageAgain() = runTest {
        repository.pages += ApiResult.Success(listOf(issue(1)))
        repository.pages += ApiResult.Failure(ApiError.Network)
        repository.pages += ApiResult.Success(listOf(issue(1), issue(2)))

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.refresh()
        viewModel.retry()

        assertEquals(listOf(1, 2), viewModel.state.value.items.map { it.number })
        assertEquals(1, repository.calls.last().second)
    }

    @Test
    fun failureIsReportedAndStopsPaging() = runTest {
        repository.pages += ApiResult.Failure(ApiError.Forbidden)

        val viewModel = RepoIssuesViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(ApiError.Forbidden, viewModel.state.value.error)
        assertEquals(1, repository.calls.size)
    }

    private fun issue(number: Int) = IssueSummary(
        number = number,
        title = "Issue $number",
        state = "open",
        authorLogin = "alice",
        authorAvatarUrl = null,
        updatedAt = null,
    )

    private class FakeIssueRepository : IssueRepository {
        val pages = ArrayDeque<ApiResult<List<IssueSummary>>>()
        val calls = mutableListOf<Triple<IssueState, Int, Int>>()

        override suspend fun listRepo(
            owner: String,
            repo: String,
            state: IssueState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<IssueSummary>> {
            calls += Triple(state, page, perPage)
            return when (val next = pages.removeFirst()) {
                is ApiResult.Success -> ApiResult.Success(PagedItems(next.value))
                is ApiResult.Failure -> next
            }
        }

        override suspend fun get(owner: String, repo: String, number: Int): ApiResult<IssueDetail> =
            ApiResult.Failure(ApiError.Unexpected())

        override suspend fun listComments(
            owner: String,
            repo: String,
            number: Int,
            page: Int,
            perPage: Int,
        ): ApiResult<List<IssueComment>> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun createComment(
            owner: String,
            repo: String,
            number: Int,
            body: String,
        ): ApiResult<IssueComment> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun close(
            owner: String,
            repo: String,
            number: Int,
            title: String,
        ): ApiResult<Unit> = ApiResult.Failure(ApiError.Unexpected())
    }
}
