package com.hfad.atomgit

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hfad.atomgit.data.model.ThemeMode
import com.hfad.atomgit.navigation.NotificationExtraKind
import com.hfad.atomgit.navigation.NotificationExtraNumber
import com.hfad.atomgit.navigation.NotificationExtraOwner
import com.hfad.atomgit.navigation.NotificationExtraRepo
import com.hfad.atomgit.navigation.notificationRoute
import com.hfad.atomgit.notification.NotificationOpener
import com.hfad.atomgit.ui.auth.AuthGate
import com.hfad.atomgit.ui.theme.AtomGitTheme
import com.hfad.atomgit.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var notificationOpener: NotificationOpener

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) deliverNotification(intent)
        enableEdgeToEdge()
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.System -> systemDark
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            AtomGitTheme(darkTheme = darkTheme) {
                AuthGate(onExit = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deliverNotification(intent)
    }

    private fun deliverNotification(intent: Intent?) {
        val route = notificationRoute(
            kind = intent?.getStringExtra(NotificationExtraKind),
            owner = intent?.getStringExtra(NotificationExtraOwner),
            repo = intent?.getStringExtra(NotificationExtraRepo),
            number = intent?.getIntExtra(NotificationExtraNumber, 0) ?: 0,
        ) ?: return
        notificationOpener.open(route)
    }
}
