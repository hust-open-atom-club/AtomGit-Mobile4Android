package com.hfad.atomgit.ui.org

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.Org
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.OrgRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrgViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOrgRepository()

    @Test
    fun orgDetailLoadsHeaderAndFirstPage() = runTest {
        repository.orgs += ApiResult.Success(Org(login = "acme", name = "Acme"))
        repository.repoPages += ApiResult.Success(listOf(repo("acme", "a"), repo("acme", "b")))

        val viewModel = OrgDetailViewModel(repository)
        viewModel.start("acme")

        val state = viewModel.state.value
        assertEquals("Acme", state.detail?.displayName)
        assertEquals(listOf("a", "b"), state.repos.map { it.path })
        assertFalse(state.isLoading)
        assertFalse(state.endReached)
        assertNull(state.reposError)
    }

    @Test
    fun orgDetailReportsOrgFailure() = runTest {
        repository.orgs += ApiResult.Failure(ApiError.Forbidden)
        repository.repoPages += ApiResult.Failure(ApiError.Forbidden)

        val viewModel = OrgDetailViewModel(repository)
        viewModel.start("acme")

        val state = viewModel.state.value
        assertEquals(ApiError.Forbidden, state.error)
        assertFalse(state.isLoading)
        assertTrue(state.repos.isEmpty())
    }

    @Test
    fun orgDetailLoadMoreAppendsWithoutDuplicates() = runTest {
        repository.orgs += ApiResult.Success(Org(login = "acme"))
        repository.repoPages += ApiResult.Success(listOf(repo("acme", "a")))
        repository.repoPages += ApiResult.Success(listOf(repo("acme", "a"), repo("acme", "b")))

        val viewModel = OrgDetailViewModel(repository)
        viewModel.start("acme")
        viewModel.loadMore()

        assertEquals(listOf("a", "b"), viewModel.state.value.repos.map { it.path })
    }

    @Test
    fun orgDetailKeepsPagingWhenOnlyMetadataFails() = runTest {
        repository.orgs += ApiResult.Failure(ApiError.Forbidden)
        repository.repoPages += ApiResult.Success(listOf(repo("acme", "a")))
        repository.repoPages += ApiResult.Success(listOf(repo("acme", "b")))

        val viewModel = OrgDetailViewModel(repository)
        viewModel.start("acme")
        assertEquals(ApiError.Forbidden, viewModel.state.value.error)

        viewModel.loadMore()

        assertEquals(listOf("a", "b"), viewModel.state.value.repos.map { it.path })
    }

    @Test
    fun orgListLoadsFirstPage() = runTest {
        repository.listPages += ApiResult.Success(
            listOf(Org(login = "acme"), Org(login = "beta", name = "Beta")),
        )

        val viewModel = OrgListViewModel(repository)

        val state = viewModel.state.value
        assertEquals(listOf("acme", "beta"), state.items.map { it.login })
        assertFalse(state.isLoading)
        assertEquals(1 to 30, repository.listCalls.single())
    }

    private fun org(login: String) = Org(login = login)

    private fun repo(owner: String, path: String) = RepoSummary(
        ownerPath = owner,
        path = path,
        name = path,
    )

    private class FakeOrgRepository : OrgRepository {
        val orgs = ArrayDeque<ApiResult<Org>>()
        val repoPages = ArrayDeque<ApiResult<List<RepoSummary>>>()
        val listPages = ArrayDeque<ApiResult<List<Org>>>()
        val listCalls = mutableListOf<Pair<Int, Int>>()

        override suspend fun listMine(page: Int, perPage: Int): ApiResult<PagedItems<Org>> {
            listCalls += page to perPage
            return when (val next = listPages.removeFirst()) {
                is ApiResult.Success -> ApiResult.Success(PagedItems(next.value))
                is ApiResult.Failure -> next
            }
        }

        override suspend fun get(org: String): ApiResult<Org> = orgs.removeFirst()

        override suspend fun listRepos(
            org: String,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<RepoSummary>> {
            return when (val next = repoPages.removeFirst()) {
                is ApiResult.Success -> ApiResult.Success(PagedItems(next.value))
                is ApiResult.Failure -> next
            }
        }
    }
}
