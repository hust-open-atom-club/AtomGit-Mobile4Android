package com.hfad.atomgit.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkflowRunTest {

    @Test
    fun statusMapsEveryDocumentedValue() {
        assertEquals(WorkflowStatus.Completed, workflowStatusOf("COMPLETED"))
        assertEquals(WorkflowStatus.Running, workflowStatusOf("running"))
        assertEquals(WorkflowStatus.Failed, workflowStatusOf("FAILED"))
        assertEquals(WorkflowStatus.Canceled, workflowStatusOf("CANCELED"))
        assertEquals(WorkflowStatus.Canceled, workflowStatusOf("cancelled"))
        assertEquals(WorkflowStatus.Ignored, workflowStatusOf("IGNORED"))
        assertEquals(WorkflowStatus.Paused, workflowStatusOf("PAUSED"))
        assertEquals(WorkflowStatus.Suspended, workflowStatusOf("SUSPEND"))
        assertEquals(WorkflowStatus.Unknown, workflowStatusOf("SOMETHING_NEW"))
        assertEquals(WorkflowStatus.Unknown, workflowStatusOf(null))
    }

    @Test
    fun durationNeedsBothTimestamps() {
        val running = run(start = 1_000L, end = null)
        assertNull(running.durationMillis)

        val done = run(start = 1_000L, end = 16_000L)
        assertEquals(15_000L, done.durationMillis)
    }

    @Test
    fun negativeDurationIsDropped() {
        assertNull(run(start = 16_000L, end = 1_000L).durationMillis)
    }

    private fun run(start: Long?, end: Long?) = WorkflowRun(
        runId = "run-1",
        name = "probe",
        title = null,
        status = "COMPLETED",
        event = null,
        runNumber = 1,
        headBranch = null,
        headSha = null,
        actorLogin = null,
        startTime = start,
        endTime = end,
    )
}
