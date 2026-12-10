package com.hfad.atomgit.ui.pull

import com.hfad.atomgit.MainDispatcherRule
import com.hfad.atomgit.data.model.CodeViewerPreferences
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullFileKind
import com.hfad.atomgit.data.model.PullParticipant
import com.hfad.atomgit.data.model.PullStatus
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.repository.CodeViewerPreferencesRepository
import com.hfad.atomgit.data.repository.PullRepository
import com.hfad.atomgit.data.repository.TodoListRefresh
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PullDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePullRepository()
    private val accountSource = CurrentAccountSource().apply { set(id = "acct-1", login = "alice") }
    private val listRefresh = TodoListRefresh()

    @Test
    fun startLoadsPullFilesAndComments() = runTest {
        repository.enqueueGet(ApiResult.Success(pull(state = "open")))
        repository.enqueueFiles(ApiResult.Success(listOf(file(PullFileKind.Deleted))))
        repository.enqueueComments(ApiResult.Success(listOf(comment(11, "第一条"))))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)

        val state = viewModel.state.value
        assertEquals(PullStatus.Open, state.pull?.status)
        assertEquals(PullFileKind.Deleted, state.files.single().kind)
        assertEquals(listOf(11L), state.comments.map { it.id })
        assertEquals(listOf("get", "files", "comments:1"), repository.calls)
    }

    @Test
    fun approveDoesNotSendWhenHeadChanged() = runTest {
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueFiles(ApiResult.Success(emptyList()))
        repository.enqueueComments(ApiResult.Success(emptyList()))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "bbb")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.approve()

        assertEquals(PullStaleNotice, viewModel.state.value.notice)
        assertEquals("bbb", viewModel.state.value.pull?.headSha)
        assertTrue(repository.calls.none { it == "approve" })
        assertEquals(1, listRefresh.epoch.value)
    }

    @Test
    fun approveKeepsPullOpenUntilRereadSaysMerged() = runTest {
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueFiles(ApiResult.Success(emptyList()))
        repository.enqueueComments(ApiResult.Success(emptyList()))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueApprove(ApiResult.Success(Unit))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.approve()

        assertEquals(PullStatus.Open, viewModel.state.value.pull?.status)
        assertEquals(PullApproveNotMerged, viewModel.state.value.notice)
        assertEquals(listOf("get", "files", "comments:1", "get", "approve", "get"), repository.calls)
    }

    @Test
    fun mergeShowsMergedOnlyAfterReread() = runTest {
        enqueueOpen()
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueMerge(ApiResult.Success(Unit))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.merge()

        assertEquals(PullStatus.Open, viewModel.state.value.pull?.status)
        assertEquals(PullWriteUnconfirmed, viewModel.state.value.notice)

        enqueueOpen()
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueMerge(ApiResult.Success(Unit))
        repository.enqueueGet(
            ApiResult.Success(pull(state = "merged", headSha = "aaa", mergedAt = "2026-03-03T00:00:00Z")),
        )
        val confirmed = viewModel()
        confirmed.start("acme", "demo", 7)
        confirmed.merge()

        assertEquals(PullStatus.Merged, confirmed.state.value.pull?.status)
        assertNull(confirmed.state.value.notice)
    }

    @Test
    fun closeShowsClosedOnlyAfterReread() = runTest {
        enqueueOpen()
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueClose(ApiResult.Success(Unit))
        repository.enqueueGet(ApiResult.Success(pull(state = "closed", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.close()

        assertEquals(PullStatus.Closed, viewModel.state.value.pull?.status)
        assertNull(viewModel.state.value.notice)
        assertTrue(repository.calls.contains("close"))
    }

    @Test
    fun rejectedMergeDoesNotChangeOpenStatus() = runTest {
        enqueueOpen()
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueMerge(ApiResult.Failure(ApiError.Unexpected(405, "cannot be merged automatically")))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.merge()

        assertEquals(PullStatus.Open, viewModel.state.value.pull?.status)
        assertEquals(
            "cannot be merged automatically",
            (viewModel.state.value.actionError as ApiError.Unexpected).message,
        )
    }

    @Test
    fun uncertainMergeIsNotSentTwice() = runTest {
        enqueueOpen()
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueMerge(ApiResult.Failure(ApiError.WriteUncertain))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.merge()

        assertEquals(PullMergeUncertain, viewModel.state.value.syncMessage)
        assertEquals(PullStatus.Open, viewModel.state.value.pull?.status)
        assertEquals(1, repository.calls.count { it == "merge" })
    }

    @Test
    fun commentDoesNotCloseOrMerge() = runTest {
        enqueueOpen()
        repository.enqueueCreate(ApiResult.Success(comment(21, "新评论")))
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.updateDraft("新评论")
        viewModel.postComment()

        val state = viewModel.state.value
        assertEquals(listOf(21L), state.comments.map { it.id })
        assertEquals(PullStatus.Open, state.pull?.status)
        assertEquals("", state.draft)
        assertTrue(repository.calls.none { it == "merge" || it == "close" })
    }

    @Test
    fun blankCommentDoesNotCallServer() = runTest {
        enqueueOpen()

        val viewModel = viewModel()
        viewModel.start("acme", "demo", 7)
        viewModel.updateDraft("   ")
        viewModel.postComment()

        assertTrue(repository.calls.none { it == "create" })
    }

    private fun enqueueOpen() {
        repository.enqueueGet(ApiResult.Success(pull(state = "open", headSha = "aaa")))
        repository.enqueueFiles(ApiResult.Success(emptyList()))
        repository.enqueueComments(ApiResult.Success(emptyList()))
    }

    private fun viewModel() = PullDetailViewModel(
        repository,
        accountSource,
        listRefresh,
        FixedCodePreferences(),
    )

    private fun pull(
        state: String,
        headSha: String = "aaa",
        mergedAt: String? = null,
    ) = PullDetail(
        number = 7,
        title = "修复登录",
        body = "说明",
        state = state,
        mergedAt = mergedAt,
        mergeable = true,
        htmlUrl = "https://atomgit.com/acme/demo/pulls/7",
        createdAt = "2026-03-01T00:00:00Z",
        updatedAt = "2026-03-02T00:00:00Z",
        authorLogin = "alice",
        authorName = "北不选狙",
        headRef = "feature/login",
        headSha = headSha,
        baseRef = "main",
        baseSha = "def",
    )

    private fun file(kind: PullFileKind) = PullFileChange(
        path = "app/B.kt",
        previousPath = null,
        kind = kind,
        additions = 0,
        deletions = 1,
        diff = "-old",
        webUrl = null,
    )

    private fun comment(id: Long, body: String) = PullComment(
        id = id,
        body = body,
        authorLogin = "alice",
        authorName = null,
        createdAt = "2026-03-02T01:02:03Z",
    )
}

private class FixedCodePreferences : CodeViewerPreferencesRepository {
    override val preferences: StateFlow<CodeViewerPreferences> = MutableStateFlow(CodeViewerPreferences())
    override suspend fun setShowLineNumbers(enabled: Boolean) = Unit
    override suspend fun setAlwaysDarkTheme(enabled: Boolean) = Unit
    override suspend fun setOverrideSystemFontSize(enabled: Boolean) = Unit
    override suspend fun setFontSizeSp(sizeSp: Int) = Unit
    override suspend fun setWordWrap(enabled: Boolean) = Unit
}

private class FakePullRepository : PullRepository {
    val calls = mutableListOf<String>()
    private val listPages = ArrayDeque<ApiResult<PagedItems<PullSummary>>>()
    private val gets = ArrayDeque<ApiResult<PullDetail>>()
    private val files = ArrayDeque<ApiResult<List<PullFileChange>>>()
    private val comments = ArrayDeque<ApiResult<List<PullComment>>>()
    private val creates = ArrayDeque<ApiResult<PullComment>>()
    private val approves = ArrayDeque<ApiResult<Unit>>()
    private val merges = ArrayDeque<ApiResult<Unit>>()
    private val closes = ArrayDeque<ApiResult<Unit>>()

    fun enqueueGet(result: ApiResult<PullDetail>) = gets.add(result)
    fun enqueueFiles(result: ApiResult<List<PullFileChange>>) = files.add(result)
    fun enqueueComments(result: ApiResult<List<PullComment>>) = comments.add(result)
    fun enqueueCreate(result: ApiResult<PullComment>) = creates.add(result)
    fun enqueueApprove(result: ApiResult<Unit>) = approves.add(result)
    fun enqueueMerge(result: ApiResult<Unit>) = merges.add(result)
    fun enqueueClose(result: ApiResult<Unit>) = closes.add(result)

    override suspend fun listRepo(
        owner: String,
        repo: String,
        state: PullState,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<PullSummary>> {
        calls += "list:$page"
        return listPages.removeFirst()
    }

    override suspend fun get(owner: String, repo: String, number: Int): ApiResult<PullDetail> {
        calls += "get"
        return gets.removeFirst()
    }

    override suspend fun listFiles(owner: String, repo: String, number: Int): ApiResult<List<PullFileChange>> {
        calls += "files"
        return files.removeFirst()
    }

    override suspend fun listComments(
        owner: String,
        repo: String,
        number: Int,
        page: Int,
        perPage: Int,
    ): ApiResult<List<PullComment>> {
        calls += "comments:$page"
        return comments.removeFirst()
    }

    override suspend fun createComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): ApiResult<PullComment> {
        calls += "create"
        return creates.removeFirst()
    }

    override suspend fun approve(owner: String, repo: String, number: Int): ApiResult<Unit> {
        calls += "approve"
        return approves.removeFirst()
    }

    override suspend fun merge(owner: String, repo: String, number: Int): ApiResult<Unit> {
        calls += "merge"
        return merges.removeFirst()
    }

    override suspend fun close(owner: String, repo: String, number: Int): ApiResult<Unit> {
        calls += "close"
        return closes.removeFirst()
    }
}
