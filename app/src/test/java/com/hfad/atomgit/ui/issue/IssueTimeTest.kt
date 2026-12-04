package com.hfad.atomgit.ui.issue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class IssueTimeTest {

    @Test
    fun formatIssueDisplayTime_includesAbsoluteAndRelative() {
        val now = 1_764_000_000_000L
        val created = "2025-11-20T10:00:00.000Z"
        val label = formatIssueDisplayTime(created, now)
        assertNotNull(label)
        assertTrue(label!!.contains("2025-11-20"))
        assertTrue(label.contains("（"))
    }

    @Test
    fun formatIssueDisplayTime_parsesNumericOffset() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val label = formatIssueDisplayTime("2026-12-04T00:55:16+08:00", 1_764_800_000_000L)
            assertNotNull(label)
            assertTrue(label!!.startsWith("2026-12-03 16:55"))
            assertFalse(label.contains("T"))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun formatIssueAbsoluteTime_parsesIso() {
        assertEquals(
            "2025-11-20",
            formatIssueAbsoluteTime("2025-11-20T10:00:00.000Z")?.substringBefore(" "),
        )
    }
}