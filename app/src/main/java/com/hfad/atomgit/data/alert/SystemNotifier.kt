package com.hfad.atomgit.data.alert

import com.hfad.atomgit.data.model.NotificationItem

/** 把新的未读发成系统通知。没有权限时实现应直接返回。 */
interface SystemNotifier {
    fun post(items: List<NotificationItem>)
}

fun interface NotificationPermission {
    fun canPost(): Boolean
}
