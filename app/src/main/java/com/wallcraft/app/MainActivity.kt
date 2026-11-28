package com.wallcraft.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallcraft.app.data.AppSettings
import com.wallcraft.app.data.ThemeMode
import com.wallcraft.app.notifications.Notifier
import com.wallcraft.app.ui.WallCraftAppUi
import com.wallcraft.app.ui.theme.WallCraftTheme

class MainActivity : ComponentActivity() {

    private val pendingWallpaperId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            pendingWallpaperId.value = intent?.getStringExtra(Notifier.EXTRA_WALLPAPER_ID)
        }

        val container = (application as WallCraftApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            WallCraftTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColor) {
                WallCraftAppUi(
                    container = container,
                    settings = settings,
                    deepLinkWallpaperId = pendingWallpaperId.value,
                    onDeepLinkHandled = { pendingWallpaperId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_WALLPAPER_ID)?.let { pendingWallpaperId.value = it }
    }
}
