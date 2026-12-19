package com.hfad.atomgit.ui.ci

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.WorkflowRun
import com.hfad.atomgit.data.remote.api.CiStatusFilter
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.CiRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RepoCiViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeCiRepository()

    @Test
    fun startLoadsFirstPage() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-2"), run("run-1")))

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")

        val state = viewModel.state.value
        assertEquals(listOf("run-2", "run-1"), state.items.map { it.runId })
        assertFalse(state.isLoading)
        assertEquals(Triple(CiStatusFilter.All, 1, 30), repository.calls.single())
    }

    @Test
    fun selectingFilterReloadsFromFirstPage() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-2")))
        repository.pages += ApiResult.Success(listOf(run("run-1")))

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(CiStatusFilter.Failed)

        assertEquals(CiStatusFilter.Failed, viewModel.state.value.filter)
        assertEquals(listOf("run-1"), viewModel.state.value.items.map { it.runId })
        assertEquals(Triple(CiStatusFilter.Failed, 1, 30), repository.calls.last())
    }

    @Test
    fun switchingFilterDropsPreviousItemsWhenTheNewRequestFails() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-2")))
        repository.pages += ApiResult.Failure(ApiError.Network)

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.selectFilter(CiStatusFilter.Completed)

        val state = viewModel.state.value
        assertEquals(CiStatusFilter.Completed, state.filter)
        assertEquals(ApiError.Network, state.error)
        assertEquals(emptyList<String>(), state.items.map { it.runId })
    }

    @Test
    fun emptyPageEndsPaging() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-1")))
        repository.pages += ApiResult.Success(emptyList())

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertTrue(viewModel.state.value.endReached)
        viewModel.loadMore()
        assertEquals(2, repository.calls.size)
    }

    @Test
    fun loadMoreAppendsWithoutDuplicates() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-1")))
        repository.pages += ApiResult.Success(listOf(run("run-1"), run("run-0")))

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(listOf("run-1", "run-0"), viewModel.state.value.items.map { it.runId })
        assertEquals(Triple(CiStatusFilter.All, 2, 30), repository.calls.last())
    }

    @Test
    fun retryAfterFailedRefreshRequestsFirstPageAgain() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-1")))
        repository.pages += ApiResult.Failure(ApiError.Network)
        repository.pages += ApiResult.Success(listOf(run("run-2")))

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.refresh()
        viewModel.retry()

        assertEquals(listOf("run-2"), viewModel.state.value.items.map { it.runId })
        assertEquals(Triple(CiStatusFilter.All, 1, 30), repository.calls.last())
    }

    @Test
    fun retryAfterFailedLoadMoreRequestsTheSamePage() = runTest {
        repository.pages += ApiResult.Success(listOf(run("run-1")))
        repository.pages += ApiResult.Failure(ApiError.Network)
        repository.pages += ApiResult.Success(listOf(run("run-0")))

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()
        viewModel.retry()

        assertEquals(listOf("run-1", "run-0"), viewModel.state.value.items.map { it.runId })
        assertEquals(Triple(CiStatusFilter.All, 2, 30), repository.calls.last())
    }

    @Test
    fun forbiddenIsReportedAndStopsPaging() = runTest {
        repository.pages += ApiResult.Failure(ApiError.Forbidden)

        val viewModel = RepoCiViewModel(repository)
        viewModel.start("alice", "demo")
        viewModel.loadMore()

        assertEquals(ApiError.Forbidden, viewModel.state.value.error)
        assertEquals(1, repository.calls.size)
    }

    private fun run(id: String) = WorkflowRun(
        runId = id,
        name = "probe",
        title = null,
        status = "COMPLETED",
        event = null,
        runNumber = 1,
        headBranch = "main",
        headSha = null,
        actorLogin = null,
        startTime = null,
        endTime = null,
    )

    private class FakeCiRepository : CiRepository {
        val pages = ArrayDeque<ApiResult<List<WorkflowRun>>>()
        val calls = mutableListOf<Triple<CiStatusFilter, Int, Int>>()

        override suspend fun listRuns(
            owner: String,
            repo: String,
            status: CiStatusFilter,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<WorkflowRun>> {
            calls += Triple(status, page, perPage)
            return when (val next = pages.removeFirst()) {
                is ApiResult.Success -> ApiResult.Success(PagedItems(next.value))
                is ApiResult.Failure -> next
            }
        }
    }
}
