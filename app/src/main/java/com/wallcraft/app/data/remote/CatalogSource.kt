package com.wallcraft.app.data.remote

import android.content.Context
import com.wallcraft.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
data class CatalogDto(
    val version: Int = 1,
    val categories: List<CategoryDto> = emptyList(),
    val wallpapers: List<WallpaperDto> = emptyList(),
)

@Serializable
data class CategoryDto(val id: String, val name: String)

@Serializable
data class WallpaperDto(
    val id: String,
    val title: String,
    val author: String = "",
    val category: String,
    val tags: List<String> = emptyList(),
    val thumbUrl: String,
    val fullUrl: String,
    val width: Int = 1440,
    val height: Int = 2560,
    val addedAt: Long = 0L,
)

/**
 * Loads the curated catalog. When `wallcraft.catalogUrl` is set (gradle.properties) the
 * catalog is fetched from that URL — any static host works (Firebase Hosting, GitHub raw,
 * S3, your own API). Otherwise the bundled sample in assets/catalog.json is used.
 */
class CatalogSource(
    private val context: Context,
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Returns null when no remote catalog is configured. Throws on network errors. */
    suspend fun fetchRemote(): CatalogDto? = withContext(Dispatchers.IO) {
        val url = BuildConfig.CATALOG_URL
        if (url.isBlank()) return@withContext null
        val request = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body?.string() ?: throw IOException("Empty catalog")
            json.decodeFromString(CatalogDto.serializer(), body)
        }
    }

    suspend fun loadBundled(): CatalogDto = withContext(Dispatchers.IO) {
        context.assets.open("catalog.json").bufferedReader().use {
            json.decodeFromString(CatalogDto.serializer(), it.readText())
        }
    }
}
