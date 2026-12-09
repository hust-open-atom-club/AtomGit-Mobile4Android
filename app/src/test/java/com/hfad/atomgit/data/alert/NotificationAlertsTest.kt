package com.hfad.atomgit.data.alert

import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAlertsTest {

    @Test
    fun firstSyncRemembersUnreadWithoutPosting() {
        val decision = decideAlerts(
            incoming = listOf(item("1", "event"), item("2", "referer"), item("3", "other", unread = false)),
            memory = AlertMemory(),
        )

        assertTrue(decision.toPost.isEmpty())
        assertTrue(decision.memory.baselined)
        assertEquals(setOf("acme/demo/1", "acme/demo/2"), decision.memory.seenKeys)
    }

    @Test
    fun laterSyncPostsOnlyNewEventAndMention() {
        val decision = decideAlerts(
            incoming = listOf(
                item("1", "event"),
                item("2", "referer"),
                item("4", "event"),
                item("5", "watch"),
            ),
            memory = AlertMemory(baselined = true, seenKeys = setOf("acme/demo/1")),
        )

        assertEquals(listOf("2", "4"), decision.toPost.map { it.id })
        assertTrue(decision.memory.seenKeys.containsAll(setOf("acme/demo/1", "acme/demo/2", "acme/demo/4")))
    }

    @Test
    fun compactingLeavesUnpostedFreshForNextRun() {
        val remembered = (1..MaxAlertMemory).map { "acme/demo/old-$it" }.toSet()
        val fresh = (1..MaxAlertPosts + 1).map { item("${2000 + it}", "event") }
        val decision = decideAlerts(
            incoming = fresh,
            memory = AlertMemory(baselined = true, seenKeys = remembered),
        )
        val postedKeys = decision.toPost.map { it.readKey }.toSet()
        val deferred = fresh.last().readKey

        assertEquals(MaxAlertPosts, decision.toPost.size)
        assertTrue(postedKeys.all { it in decision.memory.seenKeys })
        assertTrue(deferred !in decision.memory.seenKeys)
        assertTrue(decision.memory.seenKeys.size <= MaxAlertMemory)
    }

    @Test
    fun titleUsesRepoAndNumber() {
        val issue = item("9", "event", target = NotificationTarget.Issue("acme", "demo", 9))
        val pull = item("8", "event", target = NotificationTarget.PullRequest("acme", "demo", 8))

        assertEquals("acme/demo #9", issue.alertTitle())
        assertEquals("acme/demo #8", pull.alertTitle())
        assertEquals("看一下", issue.alertBody())
    }

    private fun item(
        id: String,
        type: String,
        unread: Boolean = true,
        target: NotificationTarget = NotificationTarget.Issue("acme", "demo", id.toInt()),
    ) = NotificationItem(
        id = id,
        owner = "acme",
        repo = "demo",
        content = "看一下",
        type = type,
        unread = unread,
        updatedAt = null,
        updatedAtMillis = null,
        htmlUrl = null,
        actorLogin = "bob",
        actorName = null,
        actorAvatarUrl = null,
        target = target,
    )
}
