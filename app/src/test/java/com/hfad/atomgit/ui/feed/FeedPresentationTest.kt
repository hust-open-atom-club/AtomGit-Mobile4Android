package com.hfad.atomgit.ui.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedPresentationTest {
    private val project = FeedProject("alice", "demo")

    @Test
    fun actionLinksRouteIssuesAndPullsToTheirOwnRepository() {
        assertEquals(
            FeedTarget.Issue(FeedProject("other", "repo"), 12),
            feedEvent().copy(actionUrl = "https://atomgit.com/other/repo/issues/12#note_9").target(project),
        )
        for (kind in listOf("pulls", "pull", "merge_requests", "-/merge_requests")) {
            assertEquals(
                FeedTarget.Pull(project, 8),
                feedEvent().copy(actionUrl = "/alice/demo/$kind/8").target(null),
            )
        }
    }

    @Test
    fun notesUseProjectUrlOrSelectedProjectWithoutGuessingDisplayName() {
        val event = feedEvent().copy(noteableType = "Issue", noteableIid = 4)
        assertEquals(FeedTarget.Issue(project, 4), event.target(null))
        assertEquals(FeedTarget.Issue(project, 4), event.copy(projectUrl = null).target(project))
        assertNull(event.copy(projectUrl = null).target(null))
        assertEquals(FeedTarget.Pull(project, 4), event.copy(noteableType = "MergeRequest").target(null))
        assertEquals(FeedTarget.Issue(project, 4), event.copy(projectUrl = "/alice/demo").target(null))
        assertEquals(
            FeedTarget.Issue(project, 4),
            event.copy(projectUrl = null, actionUrl = "https://atomgit.com/alice/demo").target(null),
        )
    }

    @Test
    fun unsupportedAndExternalActionsKeepTheirWebDestination() {
        for (url in listOf("https://atomgit.com/alice/demo/commit/abc", "https://example.com/alice/demo/issues/1")) {
            assertEquals(FeedTarget.Web(url), feedEvent().copy(actionUrl = url).target(project))
        }
    }

    @Test
    fun repositoryEventsOpenRepositoryAndInvalidLinksAreSafe() {
        assertEquals(FeedTarget.Repository(project), feedEvent().target(null))
        assertNull(feedEvent().copy(projectUrl = null, actionUrl = "javascript:alert(1)").target(null))
        assertEquals(
            FeedTarget.Web("https://example.com/project"),
            feedEvent().copy(projectUrl = "https://example.com/project").target(null),
        )
        assertEquals(
            FeedTarget.Web("https://atomgit.com/alice/demo/issues/0"),
            feedEvent().copy(actionUrl = "/alice/demo/issues/0").target(null),
        )
    }

    @Test
    fun missingFieldsUseReadableFallbacksAndPreserveUnknownAction() {
        val event = feedEvent().copy(actionName = "new-server-action", title = null, noteBody = "评论正文")
        assertEquals("new-server-action", event.actionLabel)
        assertEquals("评论正文", event.contentLabel)
        assertEquals("项目活动", event.copy(actionName = " ").actionLabel)
        assertEquals("用户", event.copy(authorUsername = null).actorLabel)
    }
}
