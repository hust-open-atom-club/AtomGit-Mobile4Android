package com.hfad.atomgit.data.model

/** 仓库 PR 列表项 */
data class PullSummary(
    val number: Int,
    val title: String?,
    val state: String?,
    val mergedAt: String?,
    val authorLogin: String?,
    val authorAvatarUrl: String?,
    val updatedAt: String?,
) {
    val status: PullStatus
        get() = pullStatusOf(state, mergedAt)
}
