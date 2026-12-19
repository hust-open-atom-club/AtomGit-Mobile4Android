package com.hfad.atomgit.navigation

import androidx.navigation3.runtime.NavKey
import com.hfad.atomgit.data.model.FollowKind
import kotlinx.serialization.Serializable

/**
 * 路由 key
 */
@Serializable
sealed interface Route : NavKey

@Serializable
data object FeedRoute : Route

@Serializable
data object TodoRoute : Route

@Serializable
data object NotificationRoute : Route

@Serializable
data object ProfileRoute : Route

@Serializable
data object ProfileReposRoute : Route

@Serializable
data object OrgListRoute : Route

@Serializable
data class OrgDetailRoute(val org: String) : Route

@Serializable
data class RepoDetailRoute(val owner: String, val repo: String) : Route

@Serializable
data class FollowListRoute(
    val login: String,
    val kind: FollowKind = FollowKind.Followers,
) : Route

@Serializable
data class UserProfileRoute(val login: String) : Route

@Serializable
data object SettingsRoute : Route

@Serializable
data object CodeViewerSettingsRoute : Route

@Serializable
data class CodeViewerRoute(
    val owner: String = "",
    val repo: String = "",
    val path: String = "",
    val ref: String = "HEAD",
    val sample: Boolean = false,
) : Route

/** 共用 Issue 详情路由 */
@Serializable
data class RepoIssuesRoute(val owner: String, val repo: String) : Route

/** 共用 PR 列表路由 */
@Serializable
data class RepoPullsRoute(val owner: String, val repo: String) : Route

/** 共用流水线运行列表路由 */
@Serializable
data class RepoCiRoute(val owner: String, val repo: String) : Route

@Serializable
data class IssueDetailRoute(
    val owner: String,
    val repo: String,
    val number: Int,
    val commentId: Long? = null,
) : Route

/** 共用 PR 详情路由。 */
@Serializable
data class PullDetailRoute(
    val owner: String,
    val repo: String,
    val number: Int,
) : Route

/**
 * 底部四个入口
 */
enum class TopLevelTab(val root: Route, val label: String) {
    Feed(FeedRoute, "动态"),
    Todo(TodoRoute, "待办"),
    Notification(NotificationRoute, "通知"),
    Profile(ProfileRoute, "我的"),
}
