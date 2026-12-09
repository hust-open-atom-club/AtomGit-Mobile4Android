package com.hfad.atomgit.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRoutesTest {

    @Test
    fun issueAndPullOpenDetail() {
        assertEquals(
            IssueDetailRoute("acme", "demo", 3),
            notificationRoute(NotificationKindIssue, "acme", "demo", 3),
        )
        assertEquals(
            PullDetailRoute("acme", "demo", 7),
            notificationRoute(NotificationKindPull, "acme", "demo", 7),
        )
    }

    @Test
    fun missingTargetOpensInbox() {
        assertEquals(NotificationRoute, notificationRoute(NotificationKindIssue, "", "demo", 3))
        assertEquals(NotificationRoute, notificationRoute(NotificationKindInbox, null, null, 0))
    }

    @Test
    fun unknownKindIsIgnored() {
        assertNull(notificationRoute(null, "acme", "demo", 3))
        assertNull(notificationRoute("watch", "acme", "demo", 3))
    }
}
