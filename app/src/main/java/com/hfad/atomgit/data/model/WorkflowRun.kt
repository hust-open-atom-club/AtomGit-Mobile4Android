package com.hfad.atomgit.data.model

/** 流水线运行记录 */
data class WorkflowRun(
    val runId: String,
    val name: String?,
    val title: String?,
    val status: String?,
    val event: String?,
    val runNumber: Int?,
    val headBranch: String?,
    val headSha: String?,
    val actorLogin: String?,
    val startTime: Long?,
    val endTime: Long?,
) {
    val state: WorkflowStatus
        get() = workflowStatusOf(status)

    /** 服务端没给结束时间是还没跑完，不能当成 0 耗时 */
    val durationMillis: Long?
        get() {
            val start = startTime ?: return null
            val end = endTime ?: return null
            return (end - start).takeIf { it >= 0 }
        }
}

/** 运行状态 */
enum class WorkflowStatus {
    Completed,
    Running,
    Failed,
    Canceled,
    Ignored,
    Paused,
    Suspended,
    Unknown,
}

internal fun workflowStatusOf(raw: String?): WorkflowStatus = when (raw?.trim()?.uppercase()) {
    "COMPLETED" -> WorkflowStatus.Completed
    "RUNNING" -> WorkflowStatus.Running
    "FAILED" -> WorkflowStatus.Failed
    "CANCELED", "CANCELLED" -> WorkflowStatus.Canceled
    "IGNORED" -> WorkflowStatus.Ignored
    "PAUSED" -> WorkflowStatus.Paused
    "SUSPEND" -> WorkflowStatus.Suspended
    else -> WorkflowStatus.Unknown
}
