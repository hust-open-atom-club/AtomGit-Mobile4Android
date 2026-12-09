package com.hfad.atomgit.notification

/** 登录且开关打开时的定时同步，以及回到前台时的一次同步。 */
interface NotificationScheduler {
    fun ensurePeriodic()

    fun syncNow()

    fun cancel()
}
