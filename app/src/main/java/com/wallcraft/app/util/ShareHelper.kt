package com.wallcraft.app.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

enum class ShareTarget(val label: String, val packages: List<String>) {
    INSTAGRAM("Instagram", listOf("com.instagram.android")),
    WHATSAPP("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
    OTHER("More apps", emptyList()),
}

object ShareHelper {

    fun isInstalled(context: Context, packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /**
     * Shares the image straight into the target app. Instagram opens its own picker
     * (Feed, Story, Reels or Direct); WhatsApp opens its chat picker with the caption.
     * Returns false if the target app isn't installed.
     */
    fun share(context: Context, uri: Uri, target: ShareTarget, caption: String?): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            caption?.let { putExtra(Intent.EXTRA_TEXT, it) }
            clipData = ClipData.newRawUri("wallpaper", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (target == ShareTarget.OTHER) {
            context.startActivity(Intent.createChooser(send, "Share wallpaper"))
            return true
        }

        val pkg = target.packages.firstOrNull { isInstalled(context, it) } ?: return false
        return try {
            context.startActivity(send.setPackage(pkg))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun openStore(context: Context, target: ShareTarget) {
        val pkg = target.packages.firstOrNull() ?: return
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        try {
            context.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
            )
        }
    }
}
