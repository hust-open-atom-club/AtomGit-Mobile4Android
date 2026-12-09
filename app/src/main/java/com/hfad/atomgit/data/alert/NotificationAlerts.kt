package com.hfad.atomgit.data.alert

import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget

/** 一次同步里最多弹出的条数，其余留到下一次。 */
internal const val MaxAlertPosts = 8

/** 记住的 id 上限。超出后丢掉最旧的已见记录，没弹出的新通知不记入。 */
internal const val MaxAlertMemory = 400

data class AlertMemory(
    val baselined: Boolean = false,
    val seenKeys: Set<String> = emptySet(),
)

data class AlertDecision(
    val toPost: List<NotificationItem>,
    val memory: AlertMemory,
)

/** 操作和 @。其它类型只留在收件箱。 */
internal fun NotificationItem.isAlertable(): Boolean {
    val kind = type?.trim()?.lowercase()
    return kind == "event" || kind == "referer"
}

internal fun NotificationItem.alertTitle(): String {
    val number = when (val target = target) {
        is NotificationTarget.Issue -> target.number
        is NotificationTarget.PullRequest -> target.number
        else -> null
    }
    return if (number != null) "$owner/$repo #$number" else "$owner/$repo"
}

internal fun NotificationItem.alertBody(): String =
    content?.trim()?.takeIf { it.isNotEmpty() } ?: "有新的操作通知"

/**
 * 尚未建立基线时只记下当前未读，不弹出。
 * 之后只弹出没见过的未读操作 / @。
 */
internal fun decideAlerts(
    incoming: List<NotificationItem>,
    memory: AlertMemory,
): AlertDecision {
    val actionable = incoming.filter { it.unread && it.isAlertable() }
    if (!memory.baselined) {
        return AlertDecision(
            toPost = emptyList(),
            memory = AlertMemory(
                baselined = true,
                seenKeys = actionable.map { it.readKey }.toSet(),
            ),
        )
    }
    val fresh = actionable.filter { it.readKey !in memory.seenKeys }
    val posted = fresh.take(MaxAlertPosts)
    val postedKeys = posted.map { it.readKey }
    val next = memory.seenKeys + postedKeys
    val seen = if (next.size <= MaxAlertMemory) {
        next
    } else {
        // 只保留已经见过的和这次真正弹出的。没排上的新通知留给下一次。
        val room = (MaxAlertMemory - postedKeys.size).coerceAtLeast(0)
        postedKeys.toSet() + memory.seenKeys.take(room)
    }
    return AlertDecision(
        toPost = posted,
        memory = AlertMemory(baselined = true, seenKeys = seen),
    )
}
