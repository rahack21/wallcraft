package com.wallcraft.app

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.wallcraft.app.data.ImageStore
import com.wallcraft.app.data.SettingsRepository
import com.wallcraft.app.data.WallpaperRepository
import com.wallcraft.app.data.local.AppDatabase
import com.wallcraft.app.data.remote.CatalogSource
import com.wallcraft.app.util.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Manual dependency container — one instance, owned by [WallCraftApp]. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(appContext.cacheDir, "http_cache"), 20L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Offline caching: a 512 MB disk cache that ignores server cache headers, so every
     * image seen once loads instantly afterwards and keeps working with no connection.
     */
    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(appContext)
            .okHttpClient { httpClient.newBuilder().cache(null).build() }
            .memoryCache { MemoryCache.Builder(appContext).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "image_cache"))
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val settings = SettingsRepository(appContext)
    val network = NetworkMonitor(appContext, appScope)
    val imageStore: ImageStore by lazy { ImageStore(appContext, imageLoader) }
    val repository: WallpaperRepository by lazy {
        WallpaperRepository(database, CatalogSource(appContext, httpClient), imageStore)
    }
}
