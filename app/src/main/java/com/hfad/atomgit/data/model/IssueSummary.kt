package com.hfad.atomgit.data.model

/** 仓库 Issue 列表项 */
data class IssueSummary(
    val number: Int,
    val title: String?,
    val state: String?,
    val authorLogin: String?,
    val authorAvatarUrl: String?,
    val updatedAt: String?,
    val labels: List<IssueLabel> = emptyList(),
)
