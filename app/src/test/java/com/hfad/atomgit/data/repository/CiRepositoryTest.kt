package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.WorkflowStatus
import com.hfad.atomgit.data.remote.RemoteTestFixture
import com.hfad.atomgit.data.remote.api.CiStatusFilter
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CiRepositoryTest {

    private lateinit var fixture: RemoteTestFixture
    private lateinit var accountSource: CurrentAccountSource
    private lateinit var repository: CiRepository

    @Before
    fun setUp() {
        fixture = RemoteTestFixture()
        fixture.tokenProvider.setToken("test-pat")
        accountSource = CurrentAccountSource()
        accountSource.set(id = "acct-1", login = "alice")
        repository = DefaultCiRepository(
            api = fixture.v8Service(),
            accountSource = accountSource,
        )
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun listRuns_mapsRunsAndTotalCount() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(RUNS_JSON))

        val page = repository.listRuns("acme", "demo", CiStatusFilter.All, page = 1, perPage = 30).valueOrFail()

        assertEquals(listOf("run-2", "run-1"), page.items.map { it.runId })
        assertEquals(2L, page.totalCount)
        val first = page.items.first()
        assertEquals("probe", first.name)
        assertEquals(2, first.runNumber)
        assertEquals("probe-pr", first.headBranch)
        assertEquals("eca61d2825d576ba1320683d7197b14fd55745c4", first.headSha)
        assertEquals("J1113449", first.actorLogin)
        assertEquals(WorkflowStatus.Failed, first.state)
        assertEquals(WorkflowStatus.Completed, page.items[1].state)
        assertEquals(15_000L, page.items[1].durationMillis)
    }

    @Test
    fun listRuns_hitsV8PathWithBearer() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody("""{"total_count":0,"workflow_runs":[]}"""))

        repository.listRuns("acme", "demo", CiStatusFilter.All, page = 2, perPage = 30).valueOrFail()

        val recorded = fixture.server.takeRequest()
        assertEquals("/api/v8/repos/acme/demo/actions/runs?page=2&per_page=30", recorded.path)
        assertEquals("Bearer test-pat", recorded.getHeader("Authorization"))
    }

    @Test
    fun listRuns_passesStatusFilter() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody("""{"total_count":0,"workflow_runs":[]}"""))

        repository.listRuns("acme", "demo", CiStatusFilter.Failed, page = 1, perPage = 30).valueOrFail()

        assertEquals(
            "/api/v8/repos/acme/demo/actions/runs?page=1&per_page=30&status=FAILED",
            fixture.server.takeRequest().path,
        )
    }

    @Test
    fun listRuns_withoutAccount_returnsUnauthorizedWithoutRequest() = runTest {
        accountSource.clear()

        val result = repository.listRuns("acme", "demo", CiStatusFilter.All, page = 1, perPage = 30)

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, fixture.server.requestCount)
    }

    @Test
    fun listRuns_forbiddenIsNotAnEmptyList() = runTest {
        fixture.server.enqueue(
            MockResponse().setResponseCode(403).setBody("""{"error_message":"403 Forbidden - Unauthorized access"}"""),
        )

        val result = repository.listRuns("acme", "demo", CiStatusFilter.All, page = 1, perPage = 30)

        assertEquals(ApiResult.Failure(ApiError.Forbidden), result)
    }
}

private fun <T> ApiResult<T>.valueOrFail(): T = when (this) {
    is ApiResult.Success -> value
    is ApiResult.Failure -> error(error.toString())
}

private const val RUNS_JSON = """
{
  "total_count": 2,
  "workflow_runs": [
    {
      "workflow_run_id": "run-2",
      "workflow_name": "probe",
      "title": "probe",
      "status": "FAILED",
      "event": "Manual",
      "run_number": 2,
      "head_branch": "probe-pr",
      "head_sha": "eca61d2825d576ba1320683d7197b14fd55745c4",
      "actor": {"login": "J1113449"},
      "start_time": 1792739749000,
      "end_time": 1792739764000
    },
    {
      "workflow_run_id": "run-1",
      "workflow_name": "probe",
      "title": "probe",
      "status": "COMPLETED",
      "event": "Push",
      "run_number": 1,
      "head_branch": "main",
      "head_sha": "28ba726ace19f8af5e7fb872ff719636167eb39e",
      "actor": {"login": "J1113449"},
      "start_time": 1792238947000,
      "end_time": 1792238962000
    }
  ]
}
"""
