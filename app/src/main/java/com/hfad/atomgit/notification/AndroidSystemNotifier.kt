package com.hfad.atomgit.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hfad.atomgit.MainActivity
import com.hfad.atomgit.R
import com.hfad.atomgit.data.alert.SystemNotifier
import com.hfad.atomgit.data.alert.alertBody
import com.hfad.atomgit.data.alert.alertTitle
import com.hfad.atomgit.data.model.NotificationItem
import com.hfad.atomgit.data.model.NotificationTarget
import com.hfad.atomgit.navigation.NotificationExtraKind
import com.hfad.atomgit.navigation.NotificationExtraNumber
import com.hfad.atomgit.navigation.NotificationExtraOwner
import com.hfad.atomgit.navigation.NotificationExtraRepo
import com.hfad.atomgit.navigation.NotificationKindInbox
import com.hfad.atomgit.navigation.NotificationKindIssue
import com.hfad.atomgit.navigation.NotificationKindPull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val ChannelId = "atomgit_actions"

@Singleton
class AndroidSystemNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SystemNotifier {

    override fun post(items: List<NotificationItem>) {
        if (items.isEmpty() || !context.canPostNotifications()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(manager)
        items.forEach { item ->
            val notification = NotificationCompat.Builder(context, ChannelId)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(item.alertTitle())
                .setContentText(item.alertBody())
                .setStyle(NotificationCompat.BigTextStyle().bigText(item.alertBody()))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openIntent(item))
                .build()
            manager.notify(item.readKey.hashCode(), notification)
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(ChannelId) != null) return
        val channel = NotificationChannel(
            ChannelId,
            "操作通知",
            NotificationManager.IMPORTANCE_HIGH,
        )
        channel.description = "评论、评审和提及"
        manager.createNotificationChannel(channel)
    }

    private fun openIntent(item: NotificationItem): PendingIntent {
        val (kind, number) = when (val target = item.target) {
            is NotificationTarget.Issue -> NotificationKindIssue to target.number
            is NotificationTarget.PullRequest -> NotificationKindPull to target.number
            else -> NotificationKindInbox to 0
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationExtraKind, kind)
            putExtra(NotificationExtraOwner, item.owner)
            putExtra(NotificationExtraRepo, item.repo)
            putExtra(NotificationExtraNumber, number)
        }
        return PendingIntent.getActivity(
            context,
            item.readKey.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

fun Context.canPostNotifications(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}
