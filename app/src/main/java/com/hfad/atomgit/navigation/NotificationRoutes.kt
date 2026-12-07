package com.hfad.atomgit.navigation

const val NotificationExtraKind = "notification_kind"
const val NotificationExtraOwner = "notification_owner"
const val NotificationExtraRepo = "notification_repo"
const val NotificationExtraNumber = "notification_number"

const val NotificationKindIssue = "issue"
const val NotificationKindPull = "pull"
const val NotificationKindInbox = "inbox"

/** 系统通知点击要打开的路由。对不上 Issue / PR 时进收件箱。 */
fun notificationRoute(kind: String?, owner: String?, repo: String?, number: Int): Route? =
    when (kind) {
        NotificationKindIssue ->
            if (!owner.isNullOrBlank() && !repo.isNullOrBlank() && number > 0) {
                IssueDetailRoute(owner, repo, number)
            } else {
                NotificationRoute
            }
        NotificationKindPull ->
            if (!owner.isNullOrBlank() && !repo.isNullOrBlank() && number > 0) {
                PullDetailRoute(owner, repo, number)
            } else {
                NotificationRoute
            }
        NotificationKindInbox -> NotificationRoute
        else -> null
    }
