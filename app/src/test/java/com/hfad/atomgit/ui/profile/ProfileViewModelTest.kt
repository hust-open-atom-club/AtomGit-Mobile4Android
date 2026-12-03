package com.hfad.atomgit.ui.profile

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.AuthSession
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.ProfileCounts
import com.hfad.atomgit.data.model.RepoSort
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.model.RepoVisibility
import com.hfad.atomgit.data.model.UserProfile
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.LoginResult
import com.hfad.atomgit.data.repository.RepoRepository
import com.hfad.atomgit.data.repository.SessionRepository
import com.hfad.atomgit.data.repository.UserProfileRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sessionRepository = FakeSessionRepository()
    private val repoRepository = FakeRepoRepository()
    private val userProfileRepository = FakeUserProfileRepository()

    @Test
    fun loadsCountsAfterSessionRestored() = runTest {
        val viewModel = viewModel()

        sessionRepository.session.value = session("J1113449")
        advanceUntilIdle()

        assertEquals(listOf("J1113449"), userProfileRepository.logins)
        // 项目数量以「我的项目」列表为准，不用 users/{login}/repos 的公开仓库数
        assertEquals(ProfileCounts(repos = 12L, orgs = 3L, starred = 7L), viewModel.counts.value)
    }

    @Test
    fun loadCountsSkipsWithoutLogin() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(userProfileRepository.logins.isEmpty())
        assertEquals(ProfileCounts(), viewModel.counts.value)
    }

    @Test
    fun keepsNumbersBlankWhenTotalHeadersMissing() = runTest {
        userProfileRepository.nextCounts = ProfileCounts()
        repoRepository.countResult = null
        val viewModel = viewModel()

        sessionRepository.session.value = session("J1113449")
        advanceUntilIdle()

        assertEquals(ProfileCounts(), viewModel.counts.value)
    }

    @Test
    fun refreshLoadsCountsAgain() = runTest {
        val viewModel = viewModel()
        sessionRepository.session.value = session("J1113449")
        advanceUntilIdle()

        userProfileRepository.nextCounts = ProfileCounts(orgs = 4L, starred = 2L)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("J1113449", "J1113449"), userProfileRepository.logins)
        assertEquals(ProfileCounts(repos = 12L, orgs = 4L, starred = 2L), viewModel.counts.value)
    }

    @Test
    fun doesNotFallBackToPublicRepoCount() = runTest {
        val viewModel = viewModel()
        sessionRepository.session.value = session("J1113449")
        advanceUntilIdle()

        repoRepository.countResult = null
        userProfileRepository.nextCounts = ProfileCounts(repos = 5L, orgs = 3L, starred = 7L)
        viewModel.refresh()
        advanceUntilIdle()

        // my-repos 总数取不到时留空，不拿公开仓库数顶替
        assertNull(viewModel.counts.value.repos)
        assertEquals(3L, viewModel.counts.value.orgs)
        assertEquals(7L, viewModel.counts.value.starred)
    }

    private fun viewModel() = ProfileViewModel(
        repository = sessionRepository,
        repoRepository = repoRepository,
        userProfileRepository = userProfileRepository,
    )

    private fun session(login: String) = AuthSession(accountId = "1", login = login)

    private class FakeSessionRepository : SessionRepository {
        override val session = MutableStateFlow<AuthSession?>(null)
        override val expired: StateFlow<Boolean> = MutableStateFlow(false)

        override suspend fun restore() = Unit

        override suspend fun login(rawToken: String): LoginResult = LoginResult.Success

        override suspend fun refreshProfile(): Boolean = true

        override suspend fun logout() = Unit
    }

    private class FakeRepoRepository : RepoRepository {
        var calls: Int = 0
        var countResult: Long? = 12L

        override suspend fun listMine(
            query: String,
            visibility: RepoVisibility,
            sort: RepoSort,
            page: Int,
            perPage: Int,
        ): ApiResult<PagedItems<RepoSummary>> {
            calls += 1
            return ApiResult.Success(PagedItems(emptyList()))
        }

        override suspend fun countMine(): Long? {
            calls += 1
            return countResult
        }
    }

    private class FakeUserProfileRepository : UserProfileRepository {
        val logins = mutableListOf<String>()
        var nextCounts = ProfileCounts(orgs = 3L, starred = 7L)

        override suspend fun get(login: String): ApiResult<UserProfile> {
            logins += login
            return ApiResult.Success(UserProfile(login = login))
        }

        override suspend fun counts(login: String): ProfileCounts = orgAndStarCounts(login)

        override suspend fun orgAndStarCounts(login: String): ProfileCounts {
            logins += login
            return nextCounts
        }
    }
}
