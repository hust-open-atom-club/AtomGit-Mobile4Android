package com.hfad.atomgit.data.repository.mapping

import com.hfad.atomgit.data.model.WorkflowRun
import com.hfad.atomgit.data.remote.dto.WorkflowRunDto

internal fun WorkflowRunDto.toWorkflowRun(): WorkflowRun = WorkflowRun(
    runId = workflowRunId,
    name = workflowName?.trim()?.takeIf { it.isNotEmpty() },
    title = title?.trim()?.takeIf { it.isNotEmpty() },
    status = status?.trim()?.takeIf { it.isNotEmpty() },
    event = event?.trim()?.takeIf { it.isNotEmpty() },
    runNumber = runNumber,
    headBranch = headBranch?.trim()?.takeIf { it.isNotEmpty() },
    headSha = headSha?.trim()?.takeIf { it.isNotEmpty() },
    actorLogin = actor?.login?.trim()?.takeIf { it.isNotEmpty() },
    startTime = startTime,
    endTime = endTime,
)
