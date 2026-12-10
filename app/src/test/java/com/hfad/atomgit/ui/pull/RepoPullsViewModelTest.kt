package com.hfad.atomgit.ui.pull

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.PullRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class RepoPullsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePullListRepository()

    @Test
    fun startLoadsFirstPageWithOpenFilter() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1), pull(2)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")

        val state = viewModel.state.value
        assertEquals(listOf(1, 2), state.items.map { it.number })
        assertEquals(PullState.Open, state.filter)
        assertFalse(state.isLoading)
        assertEquals(Triple(PullState.Open, 1, 30), repository.calls.single())
    }

    @Test
    fun selectingFilterReloadsFromFirstPage() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Success(listOf(pull(3)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(PullState.Closed)

        assertEquals(listOf(3), viewModel.state.value.items.map { it.number })
        assertEquals(PullState.Closed, repository.calls.last().first)
        assertEquals(1, repository.calls.last().second)
    }

    @Test
    fun selectingMergedRequestsItsOwnState() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Success(listOf(pull(2)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(PullState.Merged)

        assertEquals(PullState.Merged, viewModel.state.value.filter)
        assertEquals(PullState.Merged, repository.calls.last().first)
    }

    @Test
    fun loadMoreAppendsWithoutDuplicates() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Success(listOf(pull(1), pull(2)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(listOf(1, 2), viewModel.state.value.items.map { it.number })
        assertEquals(2, repository.calls.last().second)
    }

    @Test
    fun switchingFilterDropsPreviousItemsWhenTheNewRequestFails() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Failure(ApiError.Network)

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(PullState.All)

        val state = viewModel.state.value
        assertEquals(PullState.All, state.filter)
        assertEquals(ApiError.Network, state.error)
        assertEquals(emptyList<Int>(), state.items.map { it.number })
    }

    @Test
    fun retryAfterFailedRefreshRequestsFirstPageAgain() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Failure(ApiError.Network)
        repository.pages += ApiResult.Success(listOf(pull(1), pull(2)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.refresh()
        viewModel.retry()

        assertEquals(listOf(1, 2), viewModel.state.value.items.map { it.number })
        assertEquals(1, repository.calls.last().second)
    }

    @Test
    fun retryAfterFailedLoadMoreRequestsTheSamePage() = runTest {
        repository.pages += ApiResult.Success(listOf(pull(1)))
        repository.pages += ApiResult.Failure(ApiError.Network)
        repository.pages += ApiResult.Success(listOf(pull(2)))

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()
        viewModel.retry()

        assertEquals(listOf(1, 2), viewModel.state.value.items.map { it.number })
        assertEquals(2, repository.calls.last().second)
    }

    @Test
    fun failureIsReportedAndStopsPaging() = runTest {
        repository.pages += ApiResult.Failure(ApiError.Forbidden)

        val viewModel = RepoPullsViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(ApiError.Forbidden, viewModel.state.value.error)
        assertEquals(1, repository.calls.size)
    }

    private fun pull(number: Int) = PullSummary(
        number = number,
        title = "PR $number",
        state = "open",
        mergedAt = null,
        authorLogin = "alice",
        authorAvatarUrl = null,
        updatedAt = null,
    )

    private class FakePullListRepository : PullRepository {
        val pages = ArrayDeque<ApiResult<List<PullSummary>>>()
        val calls = mutableListOf<Triple<PullState, Int, Int>>()

        override suspend fun listRepo(
            owner: String,
            repo: String,
            state: PullState,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<PullSummary>> {
            calls += Triple(state, page, perPage)
            return when (val next = pages.removeFirst()) {
                is ApiResult.Success -> ApiResult.Success(PagedItems(next.value))
                is ApiResult.Failure -> next
            }
        }

        override suspend fun get(owner: String, repo: String, number: Int): ApiResult<PullDetail> =
            ApiResult.Failure(ApiError.Unexpected())

        override suspend fun listFiles(
            owner: String,
            repo: String,
            number: Int,
        ): ApiResult<List<PullFileChange>> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun listComments(
            owner: String,
            repo: String,
            number: Int,
            page: Int,
            perPage: Int,
        ): ApiResult<List<PullComment>> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun createComment(
            owner: String,
            repo: String,
            number: Int,
            body: String,
        ): ApiResult<PullComment> = ApiResult.Failure(ApiError.Unexpected())

        override suspend fun approve(owner: String, repo: String, number: Int): ApiResult<Unit> =
            ApiResult.Failure(ApiError.Unexpected())

        override suspend fun merge(owner: String, repo: String, number: Int): ApiResult<Unit> =
            ApiResult.Failure(ApiError.Unexpected())

        override suspend fun close(owner: String, repo: String, number: Int): ApiResult<Unit> =
            ApiResult.Failure(ApiError.Unexpected())
    }
}
