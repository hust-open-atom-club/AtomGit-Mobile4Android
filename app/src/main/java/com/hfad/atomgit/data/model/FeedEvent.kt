package com.hfad.atomgit.data.model

/**
 * 动态条目。没有稳定事件 id 时，去重用 [dedupeKey]。
 */
data class FeedEvent(
    val accountId: String,
    val action: Int?,
    val actionName: String?,
    val createdAt: String?,
    val projectId: Long?,
    val projectName: String?,
    val title: String?,
    val authorUsername: String?,
    val noteId: Long?,
    val noteableType: String?,
    val noteableIid: Int?,
    val actionUrl: String?,
    val projectUrl: String?,
    val authorName: String? = null,
    val authorAvatarUrl: String? = null,
    val noteBody: String? = null,
    val commitTitle: String? = null,
    val ref: String? = null,
) {
    /** 同一时刻按作者、目标和内容区分活动。 */
    val dedupeKey: String
        get() = listOf(
            accountId,
            projectId?.toString() ?: projectUrl?.takeIf { it.isNotBlank() } ?: projectName,
            createdAt,
            action?.toString() ?: actionName,
            authorUsername,
            noteId?.toString(),
            noteableType,
            noteableIid?.toString(),
            actionUrl,
            ref,
            if (noteId == null) title else null,
            if (noteId == null) noteBody else null,
            if (noteId == null) commitTitle else null,
        ).joinToString(separator = "") { value ->
            if (value == null) "-1:" else "${value.length}:$value"
        }
}

data class UserFeedPage(
    val items: List<FeedEvent>,
    /** 下一页游标；为 null 表示没有更多。 */
    val next: String?,
)

data class RepoFeedPage(
    val items: List<FeedEvent>,
    val hasNextPage: Boolean,
)

data class FeedPullRef(val owner: String, val repo: String, val number: Int)

data class FeedPullSummary(
    val state: String?,
    val sourceBranch: String?,
    val targetBranch: String?,
)
