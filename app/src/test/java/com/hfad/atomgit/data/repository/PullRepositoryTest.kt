package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.PullFileKind
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.remote.RemoteTestFixture
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PullRepositoryTest {

    private lateinit var fixture: RemoteTestFixture
    private lateinit var accountSource: CurrentAccountSource
    private lateinit var repository: PullRepository

    @Before
    fun setUp() {
        fixture = RemoteTestFixture()
        fixture.tokenProvider.setToken("test-pat")
        accountSource = CurrentAccountSource()
        accountSource.set(id = "acct-1", login = "alice")
        repository = DefaultPullRepository(
            api = fixture.v5Service(),
            accountSource = accountSource,
        )
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun get_withoutAccount_returnsUnauthorizedWithoutRequest() = runTest {
        accountSource.clear()

        val result = repository.get("acme", "demo", 7)

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, fixture.server.requestCount)
    }

    @Test
    fun get_mapsOpenPullWithoutTreatingItAsMerged() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(PULL_JSON))

        val pull = repository.get("acme", "demo", 7).valueOrFail()

        assertEquals(7, pull.number)
        assertEquals(PullStatus.Open, pull.status)
        assertEquals("feature/login", pull.headRef)
        assertEquals("abc123", pull.headSha)
        assertEquals("main", pull.baseRef)
        assertEquals("alice", pull.authorLogin)
        assertEquals(false, pull.assignees.single().accept)
        assertEquals("pending", pull.reviewers.single().acceptStatus)
        assertEquals("/api/v5/repos/acme/demo/pulls/7", fixture.server.takeRequest().path)
    }

    @Test
    fun listRepo_mapsPullsAndReadsTotals() = runTest {
        fixture.server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("total_count", "2")
                .addHeader("total_page", "1")
                .setBody(PULLS_JSON),
        )

        val page = repository.listRepo("acme", "demo", PullState.Open, page = 1, perPage = 30)
            .valueOrFail()

        assertEquals(listOf(7, 8), page.items.map { it.number })
        assertEquals(PullStatus.Open, page.items[0].status)
        assertEquals(PullStatus.Merged, page.items[1].status)
        assertEquals("alice", page.items[0].authorLogin)
        assertEquals(2L, page.totalCount)
        assertEquals(1, page.totalPage)
        assertEquals(
            "/api/v5/repos/acme/demo/pulls?state=open&page=1&per_page=30",
            fixture.server.takeRequest().path,
        )
    }

    @Test
    fun listRepo_requestsMergedAsItsOwnState() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        repository.listRepo("acme", "demo", PullState.Merged, page = 1, perPage = 30).valueOrFail()

        assertEquals(
            "/api/v5/repos/acme/demo/pulls?state=merged&page=1&per_page=30",
            fixture.server.takeRequest().path,
        )
    }

    @Test
    fun listRepo_keepsMissingTotalsAsNull() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val page = repository.listRepo("acme", "demo", PullState.All, page = 2, perPage = 30)
            .valueOrFail()

        assertTrue(page.items.isEmpty())
        assertNull(page.totalCount)
        assertNull(page.totalPage)
    }

    @Test
    fun listRepo_withoutAccount_returnsUnauthorizedWithoutRequest() = runTest {
        accountSource.clear()

        val result = repository.listRepo("acme", "demo", PullState.Open, page = 1, perPage = 30)

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, fixture.server.requestCount)
    }

    @Test
    fun listFiles_mapsKindsAndTreatsJsonFailureAsMissingBinaryHint() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(FILES_JSON))
        fixture.server.enqueue(MockResponse().setResponseCode(500).setBody("""{"message":"no"}"""))

        val files = repository.listFiles("acme", "demo", 7).valueOrFail()

        assertEquals(listOf(PullFileKind.Added, PullFileKind.Deleted), files.map { it.kind })
        assertEquals("+fun a() {}", files[0].diff?.trim())
        assertEquals(2, fixture.server.requestCount)
    }

    @Test
    fun listFiles_marksBinaryFromFilesJson() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(BINARY_FILE_JSON))
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(FILES_META_JSON))

        val files = repository.listFiles("acme", "demo", 7).valueOrFail()

        assertEquals(PullFileKind.Binary, files.single().kind)
        assertNull(files.single().diff)
    }

    @Test
    fun listComments_requestsRegularCommentType() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody(COMMENTS_JSON))

        val comments = repository.listComments("acme", "demo", 7, page = 1, perPage = 30).valueOrFail()

        assertEquals("看一下", comments.single().body)
        assertEquals(
            "/api/v5/repos/acme/demo/pulls/7/comments?page=1&per_page=30&comment_type=pr_comment",
            fixture.server.takeRequest().path,
        )
    }

    @Test
    fun createComment_postsBodyOnly() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(201).setBody(COMMENT_JSON))

        val comment = repository.createComment("acme", "demo", 7, "  看一下  ").valueOrFail()

        assertEquals("看一下", comment.body)
        val recorded = fixture.server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v5/repos/acme/demo/pulls/7/comments", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"body\":\"看一下\""))
    }

    @Test
    fun approve_postsReviewAndDoesNotParseAMergeResult() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(204))

        val result = repository.approve("acme", "demo", 7)

        assertEquals(ApiResult.Success(Unit), result)
        val recorded = fixture.server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v5/repos/acme/demo/pulls/7/review", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"action\":\"approve\""))
    }

    @Test
    fun merge_putsMergeMethodAndRequiresMergedTrue() = runTest {
        fixture.server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"sha":"abc","merged":true,"message":"ok"}"""),
        )

        val result = repository.merge("acme", "demo", 7)

        assertEquals(ApiResult.Success(Unit), result)
        val recorded = fixture.server.takeRequest()
        assertEquals("PUT", recorded.method)
        assertEquals("/api/v5/repos/acme/demo/pulls/7/merge", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"merge_method\":\"merge\""))
    }

    @Test
    fun merge_falseOrNotMergeable_isNotSuccess() = runTest {
        fixture.server.enqueue(
            MockResponse().setResponseCode(405).setBody(
                """{"sha":null,"merged":false,"message":"cannot be merged automatically"}""",
            ),
        )

        val result = repository.merge("acme", "demo", 7)

        val error = (result as ApiResult.Failure).error
        assertTrue(error is ApiError.Unexpected)
        assertEquals(405, (error as ApiError.Unexpected).code)
        assertEquals("cannot be merged automatically", error.message)
    }

    @Test
    fun close_patchesStateClosed() = runTest {
        fixture.server.enqueue(MockResponse().setResponseCode(200).setBody("""{"number":7,"state":"closed"}"""))

        val result = repository.close("acme", "demo", 7)

        assertEquals(ApiResult.Success(Unit), result)
        val recorded = fixture.server.takeRequest()
        assertEquals("PATCH", recorded.method)
        assertEquals("/api/v5/repos/acme/demo/pulls/7", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"state\":\"closed\""))
    }
}

private fun <T> ApiResult<T>.valueOrFail(): T = when (this) {
    is ApiResult.Success -> value
    is ApiResult.Failure -> error(error.toString())
}

private const val PULL_JSON = """
{
  "number": 7,
  "title": "修复登录",
  "body": "说明",
  "state": "open",
  "merged_at": null,
  "mergeable": true,
  "html_url": "https://atomgit.com/acme/demo/pulls/7",
  "head": {"ref": "feature/login", "sha": "abc123"},
  "base": {"ref": "main", "sha": "def456"},
  "user": {"login": "alice", "name": "北不选狙"},
  "assignees": [{"login": "alice", "accept": false}],
  "approval_reviewers": [{"login": "bob", "accept_status": "pending"}]
}
"""

private const val PULLS_JSON = """
[
  {"number": 7, "title": "修复登录", "state": "open", "updated_at": "2026-03-01T01:02:03Z", "user": {"login": "alice"}},
  {"number": 8, "title": "补流水线", "state": "open", "merged_at": "2026-03-02T01:02:03Z", "user": {"login": "bob"}}
]
"""

private const val FILES_JSON = """
[
  {
    "filename": "app/A.kt",
    "additions": 1,
    "deletions": 0,
    "new_file": true,
    "patch": {"diff": "+fun a() {}\n"}
  },
  {
    "filename": "app/B.kt",
    "additions": 0,
    "deletions": 1,
    "deleted_file": true,
    "patch": {"diff": "-old\n"}
  }
]
"""

private const val BINARY_FILE_JSON = """
[{"filename": "assets/logo.bin", "additions": 0, "deletions": 0}]
"""

private const val FILES_META_JSON = """
{"diffs": [{"path": "assets/logo.bin", "statistic": {"type": "binary_type"}}]}
"""

private const val COMMENTS_JSON = """
[{"id": 11, "body": "看一下", "user": {"login": "alice"}, "created_at": "2026-03-02T01:02:03Z"}]
"""

private const val COMMENT_JSON = """
{"id": 11, "body": "看一下", "user": {"login": "alice"}, "created_at": "2026-03-02T01:02:03Z"}
"""
