package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.WorkflowRun
import com.hfad.atomgit.data.remote.api.AtomGitV8Service
import com.hfad.atomgit.data.remote.api.CiStatusFilter
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.remote.error.apiCall
import com.hfad.atomgit.data.repository.mapping.toWorkflowRun
import com.hfad.atomgit.data.session.CurrentAccountSource
import javax.inject.Inject
import javax.inject.Singleton

interface CiRepository {
    suspend fun listRuns(
        owner: String,
        repo: String,
        status: CiStatusFilter,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<WorkflowRun>>
}

@Singleton
class DefaultCiRepository @Inject constructor(
    private val api: AtomGitV8Service,
    private val accountSource: CurrentAccountSource,
) : CiRepository {

    override suspend fun listRuns(
        owner: String,
        repo: String,
        status: CiStatusFilter,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<WorkflowRun>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            val body = api.listWorkflowRuns(
                owner = owner,
                repo = repo,
                page = page,
                perPage = perPage,
                status = status.wire,
            )
            PagedItems(
                items = body.workflowRuns.map { it.toWorkflowRun() },
                totalCount = body.totalCount.toLong(),
            )
        }
    }
}
