package com.wallcraft.app.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wallcraft.app.WallCraftApp
import com.wallcraft.app.data.RefreshResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Background sync: pulls the cloud catalog, posts a notification when new wallpapers
 * arrive, and pre-caches thumbnails so the gallery opens instantly (and offline).
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WallCraftApp).container
        val settings = container.settings.settings.first()
        if (settings.offlineMode) return Result.success()

        return when (val result = container.repository.refresh()) {
            is RefreshResult.Failed -> if (runAttemptCount < 3) Result.retry() else Result.failure()
            is RefreshResult.Success -> {
                val newest = result.newest
                if (result.newCount > 0 && newest != null && settings.notificationsEnabled) {
                    val image = runCatching { container.imageStore.loadBitmap(newest.thumbUrl) }.getOrNull()
                    Notifier.showUpdate(
                        context = applicationContext,
                        title = if (result.newCount == 1) "New wallpaper: ${newest.title}"
                        else "${result.newCount} new wallpapers",
                        body = "Fresh picks just landed in the gallery. Tap to take a look.",
                        wallpaperId = newest.id,
                        image = image,
                    )
                }
                container.repository.prefetchThumbnails()
                Result.success()
            }
        }
    }

    companion object {
        private const val PERIODIC = "catalog_sync"
        private const val ONE_OFF = "catalog_sync_now"

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runOnce(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONE_OFF, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
