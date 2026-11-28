package com.wallcraft.app.notifications

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.wallcraft.app.WallCraftApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Custom push notifications via Firebase Cloud Messaging. Send a *data* message to the
 * topic "wallpaper_updates" with optional keys: title, body, wallpaperId.
 * Does nothing until google-services.json is added (see README).
 */
class PushService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val container = (application as WallCraftApp).container
        val enabled = runBlocking { container.settings.settings.first().notificationsEnabled }
        if (!enabled) return

        val title = message.data["title"] ?: message.notification?.title ?: "New wallpapers"
        val body = message.data["body"] ?: message.notification?.body
            ?: "Fresh picks just landed in the gallery."
        Notifier.showUpdate(this, title, body, message.data["wallpaperId"], image = null)

        // Pull the updated catalog so the wallpaper is there when the user taps.
        SyncWorker.runOnce(this)
    }

    override fun onNewToken(token: String) {
        setSubscribed(this, true)
    }

    companion object {
        const val TOPIC = "wallpaper_updates"

        fun setSubscribed(context: Context, subscribed: Boolean) {
            if (FirebaseApp.getApps(context).isEmpty()) return // Firebase not configured
            val messaging = FirebaseMessaging.getInstance()
            if (subscribed) messaging.subscribeToTopic(TOPIC) else messaging.unsubscribeFromTopic(TOPIC)
        }
    }
}
