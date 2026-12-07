package com.hfad.atomgit.notification

import android.content.Context
import com.hfad.atomgit.data.alert.NotificationPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidNotificationPermission @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NotificationPermission {
    override fun canPost(): Boolean = context.canPostNotifications()
}
