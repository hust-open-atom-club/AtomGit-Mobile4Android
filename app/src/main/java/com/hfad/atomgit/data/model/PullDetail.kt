package com.hfad.atomgit.data.model

/**
 * PR 详情。完成态只看服务端的 [state] / [mergedAt]。
 * 批准请求成功不会把这里改成已合并。
 */
data class PullDetail(
    val number: Int,
    val title: String?,
    val body: String?,
    val state: String?,
    val mergedAt: String?,
    val mergeable: Boolean?,
    /** 服务端合并检查里未通过的项。空列表不表示可以合并。 */
    val mergeBlockers: List<String> = emptyList(),
    val htmlUrl: String?,
    val createdAt: String?,
    val updatedAt: String?,
    val authorLogin: String?,
    val authorName: String?,
    val authorAvatarUrl: String? = null,
    val headRef: String?,
    val headSha: String?,
    val baseRef: String?,
    val baseSha: String?,
    val assignees: List<PullParticipant> = emptyList(),
    val reviewers: List<PullParticipant> = emptyList(),
) {
    val authorLabel: String
        get() = authorName.displayName() ?: authorLogin.displayName() ?: "未知用户"

    val status: PullStatus
        get() = pullStatusOf(state, mergedAt)
}

/** 完成态只看服务端 state / merged_at，批准结果不参与判断 */
internal fun pullStatusOf(state: String?, mergedAt: String?): PullStatus = when {
    !mergedAt.isNullOrBlank() || state.equals("merged", ignoreCase = true) -> PullStatus.Merged
    state.equals("closed", ignoreCase = true) -> PullStatus.Closed
    state.equals("open", ignoreCase = true) ||
        state.equals("opened", ignoreCase = true) ||
        state.equals("reopened", ignoreCase = true) -> PullStatus.Open
    else -> PullStatus.Unknown
}

enum class PullStatus {
    Open,
    Merged,
    Closed,
    Unknown,
}

data class PullParticipant(
    val login: String?,
    val name: String?,
    val accept: Boolean?,
    val acceptStatus: String?,
) {
    val label: String
        get() = name.displayName() ?: login.displayName() ?: "未知用户"
}

data class PullComment(
    val id: Long?,
    val body: String?,
    val authorLogin: String?,
    val authorName: String?,
    val authorAvatarUrl: String? = null,
    val createdAt: String?,
) {
    val authorLabel: String
        get() = authorName.displayName() ?: authorLogin.displayName() ?: "未知用户"
}

/** 基础 diff 要分开的文件形态。超过上限的补丁不放进 [diff]。 */
enum class PullFileKind {
    Added,
    Deleted,
    Renamed,
    Modified,
    Binary,
    Truncated,
}

data class PullFileChange(
    val path: String,
    val previousPath: String?,
    val kind: PullFileKind,
    val additions: Int,
    val deletions: Int,
    val diff: String?,
    val webUrl: String?,
)

/** 批准或合并前比对的版本。head 或完成态变了就不能按用户正在看的内容提交。 */
internal fun PullDetail.sameReviewTarget(other: PullDetail): Boolean =
    state.equals(other.state, ignoreCase = true) &&
        headSha == other.headSha &&
        mergedAt == other.mergedAt

private fun String?.displayName(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
