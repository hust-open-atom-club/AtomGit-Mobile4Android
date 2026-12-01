package com.hfad.atomgit.ui.issue

import com.hfad.atomgit.data.model.IssueComment
import com.hfad.atomgit.data.model.IssueDetail
import com.hfad.atomgit.data.remote.error.ApiError
import org.junit.Assert.assertEquals
import org.junit.Test

class IssueCommentLocationTest {
    private val state = IssueDetailUiState(
        issue = IssueDetail(3, "标题", null, "open", null, null, null, null, "alice", null),
        comments = listOf(comment(11), comment(12)),
        commentPage = 1,
    )

    @Test
    fun targetIndexIncludesHeaderAndCommentsTitle() {
        assertEquals(IssueCommentLocation.Found(3), issueCommentLocation(state, 12))
    }

    @Test
    fun noticesBeforeHeaderShiftTheTargetIndex() {
        assertEquals(
            IssueCommentLocation.Found(5),
            issueCommentLocation(state.copy(syncMessage = "待同步", error = ApiError.Network), 12),
        )
    }

    @Test
    fun targetInLaterPageLoadsMoreUntilFound() {
        assertEquals(IssueCommentLocation.LoadMore, issueCommentLocation(state, 31))
        assertEquals(
            IssueCommentLocation.Waiting,
            issueCommentLocation(state.copy(isLoadingComments = true), 31),
        )
        val nextPage = state.copy(comments = state.comments + comment(31), commentPage = 2)
        assertEquals(IssueCommentLocation.Found(4), issueCommentLocation(nextPage, 31))
    }

    @Test
    fun deletedCommentStopsAtLastPage() {
        assertEquals(
            IssueCommentLocation.Missing,
            issueCommentLocation(state.copy(commentsEndReached = true), 31),
        )
        assertEquals(
            IssueCommentLocation.Found(3),
            issueCommentLocation(state.copy(commentsEndReached = true), 12),
        )
    }

    @Test
    fun failedPageWaitsForUserRetryThenContinues() {
        assertEquals(
            IssueCommentLocation.Waiting,
            issueCommentLocation(state.copy(commentsError = ApiError.Network), 31),
        )
        assertEquals(IssueCommentLocation.LoadMore, issueCommentLocation(state, 31))
    }

    @Test
    fun missingIdOrUnloadedDetailsDoNotStartPagination() {
        for (id in listOf(null, 0L, -1L)) {
            assertEquals(IssueCommentLocation.Waiting, issueCommentLocation(state, id))
        }
        for (pending in listOf(
            state.copy(issue = null),
            state.copy(isLoading = true),
            state.copy(isLoadingComments = true),
            state.copy(commentPage = 0),
            state.copy(isPosting = true),
        )) {
            assertEquals(IssueCommentLocation.Waiting, issueCommentLocation(pending, 31))
        }
    }

    private fun comment(id: Long) = IssueComment(id, "评论", "alice", null, createdAt = null)
}
