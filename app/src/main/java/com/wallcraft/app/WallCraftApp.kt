package com.wallcraft.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.wallcraft.app.notifications.Notifier
import com.wallcraft.app.notifications.PushService
import com.wallcraft.app.notifications.SyncWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WallCraftApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifier.createChannels(this)
        SyncWorker.schedule(this)
        container.appScope.launch {
            val enabled = container.settings.settings.first().notificationsEnabled
            PushService.setSubscribed(this@WallCraftApp, enabled)
        }
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
