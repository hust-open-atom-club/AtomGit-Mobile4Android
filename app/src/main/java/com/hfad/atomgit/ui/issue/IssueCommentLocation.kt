package com.hfad.atomgit.ui.issue

internal sealed interface IssueCommentLocation {
    data object Waiting : IssueCommentLocation
    data object LoadMore : IssueCommentLocation
    data object Missing : IssueCommentLocation
    data class Found(val itemIndex: Int) : IssueCommentLocation
}

internal fun issueCommentLocation(
    state: IssueDetailUiState,
    commentId: Long?
): IssueCommentLocation {
    if (commentId == null || commentId <= 0 || state.issue == null || state.isLoading || state.isLoadingComments) {
        return IssueCommentLocation.Waiting
    }
    val commentIndex = state.comments.indexOfFirst { it.id == commentId }
    if (commentIndex >= 0) {
        val headerCount =
            2 + (if (state.syncMessage != null) 1 else 0) + (if (state.error != null) 1 else 0)
        return IssueCommentLocation.Found(headerCount + commentIndex)
    }
    return when {
        state.commentsError != null || state.commentPage <= 0 -> IssueCommentLocation.Waiting
        state.commentsEndReached -> IssueCommentLocation.Missing
        state.isPosting -> IssueCommentLocation.Waiting
        else -> IssueCommentLocation.LoadMore
    }
}
