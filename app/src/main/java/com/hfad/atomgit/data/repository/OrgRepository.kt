package com.hfad.atomgit.data.repository

import com.hfad.atomgit.data.model.Org
import com.hfad.atomgit.data.model.PagedItems
import com.hfad.atomgit.data.model.RepoSummary
import com.hfad.atomgit.data.remote.api.AtomGitV5Service
import com.hfad.atomgit.data.remote.dto.OrgDto
import com.hfad.atomgit.data.remote.error.ApiResult
import com.hfad.atomgit.data.remote.error.apiCall
import com.hfad.atomgit.data.remote.error.requireBody
import com.hfad.atomgit.data.remote.totalCountHeader
import com.hfad.atomgit.data.remote.totalPageHeader
import com.hfad.atomgit.data.repository.mapping.toRepoSummary
import javax.inject.Inject
import javax.inject.Singleton

/** 我的组织，以及组织下当前用户可访问的项目 */
interface OrgRepository {
    suspend fun listMine(page: Int, perPage: Int): ApiResult<PagedItems<Org>>

    suspend fun get(org: String): ApiResult<Org>

    suspend fun listRepos(org: String, page: Int, perPage: Int): ApiResult<PagedItems<RepoSummary>>
}

@Singleton
class DefaultOrgRepository @Inject constructor(
    private val api: AtomGitV5Service,
) : OrgRepository {

    override suspend fun listMine(page: Int, perPage: Int): ApiResult<PagedItems<Org>> = apiCall {
        val response = api.listAuthenticatedUserOrgs(page = page, perPage = perPage)
        PagedItems(
            items = response.requireBody().map { it.toOrg() },
            totalCount = response.totalCountHeader(),
            totalPage = response.totalPageHeader(),
        )
    }

    override suspend fun get(org: String): ApiResult<Org> = apiCall {
        api.getOrg(org).toOrg()
    }

    override suspend fun listRepos(
        org: String,
        page: Int,
        perPage: Int,
    ): ApiResult<PagedItems<RepoSummary>> = apiCall {
        val response = api.listOrgRepos(org = org, page = page, perPage = perPage)
        PagedItems(
            items = response.requireBody().map { it.toRepoSummary() },
            totalCount = response.totalCountHeader(),
            totalPage = response.totalPageHeader(),
        )
    }
}

private fun OrgDto.toOrg(): Org = Org(
    login = login?.trim().orEmpty(),
    name = name,
    avatarUrl = avatarUrl,
    htmlUrl = htmlUrl,
)
