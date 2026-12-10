package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.PullComment
import com.hfad.atomgit.data.model.PullDetail
import com.hfad.atomgit.data.model.PullFileChange
import com.hfad.atomgit.data.model.PullSummary
import com.hfad.atomgit.data.remote.api.AtomGitV5Service
import com.hfad.atomgit.data.remote.api.PullState
import com.hfad.atomgit.data.remote.dto.CommentBody
import com.hfad.atomgit.data.remote.dto.MergePullRequestBody
import com.hfad.atomgit.data.remote.dto.UpdatePullRequestBody
import com.hfad.atomgit.data.remote.error.ApiError
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.remote.error.apiCall
import com.hfad.atomgit.data.remote.error.apiWriteCall
import com.hfad.atomgit.data.remote.error.requireBody
import com.hfad.atomgit.data.remote.error.toApiError
import com.hfad.atomgit.data.remote.error.toWriteApiError
import com.hfad.atomgit.data.remote.totalCountHeader
import com.hfad.atomgit.data.remote.totalPageHeader
import com.hfad.atomgit.data.repository.mapping.PullCommentType
import com.hfad.atomgit.data.repository.mapping.binaryPaths
import com.hfad.atomgit.data.repository.mapping.toFileChange
import com.hfad.atomgit.data.repository.mapping.toPullComment
import com.hfad.atomgit.data.repository.mapping.toPullDetail
import com.hfad.atomgit.data.repository.mapping.toPullSummary
import com.hfad.atomgit.data.session.CurrentAccountSource
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

interface PullRepository {
    suspend fun listRepo(
        owner: String,
        repo: String,
        state: PullState,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<PullSummary>>

    suspend fun get(owner: String, repo: String, number: Int): ApiResult<PullDetail>

    suspend fun listFiles(owner: String, repo: String, number: Int): ApiResult<List<PullFileChange>>

    suspend fun listComments(
        owner: String,
        repo: String,
        number: Int,
        page: Int,
        perPage: Int,
    ): ApiResult<List<PullComment>>

    /**
     * 普通评论。2xx 只表示评论已写入，不表示 PR 已合并或已关闭。
     * 空白正文不发请求。
     */
    suspend fun createComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): ApiResult<PullComment>

    /**
     * 正式批准。成功只表示批准请求已返回，不表示已合并。
     */
    suspend fun approve(owner: String, repo: String, number: Int): ApiResult<Unit>

    /**
     * 合并。只有响应明确 `merged=true` 才算这次调用成功；调用方仍要回读详情。
     * 不强制合并。
     */
    suspend fun merge(owner: String, repo: String, number: Int): ApiResult<Unit>

    /**
     * 关闭。没有删除 PR 的接口，这里把 state 写成 closed。
     * 返回成功不代表详情已经是关闭，调用方要回读。
     */
    suspend fun close(owner: String, repo: String, number: Int): ApiResult<Unit>
}

@Singleton
class DefaultPullRepository @Inject constructor(
    private val api: AtomGitV5Service,
    private val accountSource: CurrentAccountSource,
) : PullRepository {

    override suspend fun listRepo(
        owner: String,
        repo: String,
        state: PullState,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<PullSummary>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            val response = api.listRepoPulls(owner, repo, state, page, perPage)
            PagedItems(
                items = response.requireBody().map { it.toPullSummary() },
                totalCount = response.totalCountHeader(),
                totalPage = response.totalPageHeader(),
            )
        }
    }

    override suspend fun get(owner: String, repo: String, number: Int): ApiResult<PullDetail> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall { api.getPullRequest(owner, repo, number).toPullDetail() }
    }

    override suspend fun listFiles(
        owner: String,
        repo: String,
        number: Int,
    ): ApiResult<List<PullFileChange>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            val files = api.listPullFiles(owner, repo, number)
            val binary = try {
                api.getPullFilesJson(owner, repo, number).binaryPaths()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptySet()
            }
            files.map { file ->
                val path = file.filename?.trim().orEmpty()
                file.toFileChange(binary = path.isNotEmpty() && path in binary)
            }
        }
    }

    override suspend fun listComments(
        owner: String,
        repo: String,
        number: Int,
        page: Int,
        perPage: Int,
    ): ApiResult<List<PullComment>> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiCall {
            api.listPullComments(owner, repo, number, page, perPage, PullCommentType)
                .map { it.toPullComment() }
        }
    }

    override suspend fun createComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): ApiResult<PullComment> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        val text = body.trim()
        if (text.isEmpty()) {
            return ApiResult.Failure(ApiError.Unexpected(message = "body required"))
        }
        return apiWriteCall {
            api.createPullComment(owner, repo, number, CommentBody(text)).toPullComment()
        }
    }

    override suspend fun approve(owner: String, repo: String, number: Int): ApiResult<Unit> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiWriteCall {
            val response = api.approvePullRequest(owner, repo, number)
            if (!response.isSuccessful) throw HttpException(response)
        }
    }

    override suspend fun merge(owner: String, repo: String, number: Int): ApiResult<Unit> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return try {
            val response = api.mergePullRequest(
                owner,
                repo,
                number,
                MergePullRequestBody(mergeMethod = "merge"),
            )
            when {
                response.isSuccessful && response.body()?.merged == true -> ApiResult.Success(Unit)
                response.isSuccessful -> ApiResult.Failure(
                    ApiError.Unexpected(response.code(), response.body()?.message),
                )
                else -> ApiResult.Failure(response.toApiError())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiResult.Failure(e.toWriteApiError())
        }
    }

    override suspend fun close(owner: String, repo: String, number: Int): ApiResult<Unit> {
        if (accountSource.get() == null) return ApiResult.Failure(ApiError.Unauthorized)
        return apiWriteCall {
            api.updatePullRequest(owner, repo, number, UpdatePullRequestBody(state = "closed"))
            Unit
        }
    }
}
