package com.wallcraft.app.util

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class WallpaperTarget(val label: String) {
    HOME("home screen"),
    LOCK("lock screen"),
    BOTH("home and lock screens"),
}

object WallpaperSetter {

    suspend fun apply(context: Context, bitmap: Bitmap, target: WallpaperTarget) =
        withContext(Dispatchers.IO) {
            val manager = WallpaperManager.getInstance(context)
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            manager.setBitmap(centerCropToScreen(context, bitmap), null, true, flags)
        }

    /** Crops to the screen's aspect ratio so the result matches what the preview showed. */
    private fun centerCropToScreen(context: Context, source: Bitmap): Bitmap {
        val metrics = context.resources.displayMetrics
        val screenRatio = minOf(metrics.widthPixels, metrics.heightPixels).toFloat() /
            maxOf(metrics.widthPixels, metrics.heightPixels)
        val sourceRatio = source.width.toFloat() / source.height
        return when {
            sourceRatio > screenRatio + 0.01f -> {
                val newWidth = (source.height * screenRatio).roundToInt()
                Bitmap.createBitmap(source, (source.width - newWidth) / 2, 0, newWidth, source.height)
            }
            sourceRatio < screenRatio - 0.01f -> {
                val newHeight = (source.width / screenRatio).roundToInt()
                Bitmap.createBitmap(source, 0, (source.height - newHeight) / 2, source.width, newHeight)
            }
            else -> source
        }
    }
}
