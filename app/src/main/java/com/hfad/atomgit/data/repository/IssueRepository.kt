package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.IssueComment
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.IssueDetail
import com.hfad.atomgit.data.model.IssueSummary
import com.hfad.atomgit.data.remote.api.AtomGitV5Service
import com.hfad.atomgit.data.remote.api.IssueState
import com.hfad.atomgit.data.remote.dto.CommentBody
import com.hfad.atomgit.data.remote.dto.UpdateIssueBody
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.remote.error.apiCall
import com.hfad.atomgit.data.remote.error.apiWriteCall
import com.hfad.atomgit.data.remote.error.requireBody
import com.hfad.atomgit.data.repository.mapping.toIssueComment
import com.hfad.atomgit.data.repository.mapping.toIssueDetail
import com.hfad.atomgit.data.repository.mapping.toIssueSummary
import com.hfad.atomgit.data.remote.totalCountHeader
import com.hfad.atomgit.data.remote.totalPageHeader
import com.hfad.atomgit.data.session.CurrentAccountSource
import javax.inject.Inject
import javax.inject.Singleton

interface IssueRepository {
    suspend fun listRepo(
        owner: String,
        repo: String,
        state: IssueState,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<IssueSummary>>

    suspend fun get(owner: String, repo: String, number: Int): ApiResult<IssueDetail>

    suspend fun listComments(
        owner: String,
        repo: String,
        number: Int,
        page: Int,
        perPage: Int,
    ): ApiResult<List<IssueComment>>

    /**
     * 发表普通评论。2xx 只表示评论已写入，不表示 Issue 已关闭或待办分类已变化。
     * 空白正文不发请求。
     */
    suspend fun createComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): ApiResult<IssueComment>

    /**
     * 关闭。body 里的 state 是 `close`。返回成功不代表详情已经是关闭，调用方要回读。
     * 标题为空不发请求。
     */
    suspend fun close(
        owner: String,
        repo: String,
        number: Int,
        title: String,
    ): ApiResult<Unit>
}

@Singleton
class DefaultIssueRepository @Inject constructor(
    private val api: AtomGitV5Service,
    private val accountSource: CurrentAccountSource,
) : IssueRepository {

    override suspend fun listRepo(
        owner: String,
        repo: String,
        state: IssueState,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<IssueSummary>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            val response = api.listRepoIssues(owner, repo, state, page, perPage)
            PagedItems(
                items = response.requireBody().map { it.toIssueSummary() },
                totalCount = response.totalCountHeader(),
                totalPage = response.totalPageHeader(),
            )
        }
    }

    override suspend fun get(owner: String, repo: String, number: Int): ApiResult<IssueDetail> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall { api.getIssue(owner, repo, number).toIssueDetail() }
    }

    override suspend fun listComments(
        owner: String,
        repo: String,
        number: Int,
        page: Int,
        perPage: Int,
    ): ApiResult<List<IssueComment>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            api.listIssueComments(owner, repo, number, page, perPage).map { it.toIssueComment() }
        }
    }

    override suspend fun createComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): ApiResult<IssueComment> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        val text = body.trim()
        if (text.isEmpty()) {
            return ApiResult.Failure(ApiError.Unexpected(message = "body required"))
        }
        return apiWriteCall {
            api.createIssueComment(owner, repo, number, CommentBody(text)).toIssueComment()
        }
    }

    override suspend fun close(
        owner: String,
        repo: String,
        number: Int,
        title: String,
    ): ApiResult<Unit> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        val text = title.trim()
        if (owner.isBlank() || repo.isBlank() || text.isEmpty()) {
            return ApiResult.Failure(ApiError.Unexpected(message = "title required"))
        }
        return apiWriteCall {
            api.updateIssue(
                owner = owner,
                number = number,
                body = UpdateIssueBody(repo = repo, title = text, state = "close"),
            )
            Unit
        }
    }
}
