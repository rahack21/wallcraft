package com.wallcraft.app.data

import android.graphics.Bitmap
import androidx.room.withTransaction
import com.wallcraft.app.data.local.AppDatabase
import com.wallcraft.app.data.local.CloudCategoryEntity
import com.wallcraft.app.data.local.FavoriteEntity
import com.wallcraft.app.data.local.OfflineFileEntity
import com.wallcraft.app.data.local.UserCategoryEntity
import com.wallcraft.app.data.local.UserCategoryItem
import com.wallcraft.app.data.local.WallpaperEntity
import com.wallcraft.app.data.local.WallpaperWithState
import com.wallcraft.app.data.remote.CatalogSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class WallpaperFilter(
    val query: String = "",
    val category: String? = null,
    val favoritesOnly: Boolean = false,
    val savedOnly: Boolean = false,
    val collectionId: Long? = null,
)

sealed interface RefreshResult {
    /** [newCount] is 0 on the very first sync, so the seed load never triggers a notification. */
    data class Success(val newCount: Int, val newest: WallpaperEntity?) : RefreshResult
    data class Failed(val reason: String) : RefreshResult
}

/**
 * Single source of truth. The UI always reads from Room, so every screen works offline;
 * [refresh] pulls the cloud catalog into Room whenever there is a connection.
 */
class WallpaperRepository(
    private val db: AppDatabase,
    private val source: CatalogSource,
    private val images: ImageStore,
) {
    private val wallpapers = db.wallpaperDao()
    private val favorites = db.favoriteDao()
    private val offline = db.offlineDao()
    private val userCategories = db.userCategoryDao()

    fun observeWallpapers(filter: WallpaperFilter) = wallpapers.observe(
        query = filter.query.trim(),
        category = filter.category,
        favoritesOnly = filter.favoritesOnly,
        savedOnly = filter.savedOnly,
        collectionId = filter.collectionId,
    )

    fun observeWallpaper(id: String) = wallpapers.observeOne(id)
    suspend fun getWallpaper(id: String) = wallpapers.get(id)
    fun observeCloudCategories() = wallpapers.observeCategories()

    suspend fun refresh(): RefreshResult = withContext(Dispatchers.IO) {
        val existing = wallpapers.allIds().toSet()
        val catalog = try {
            source.fetchRemote() ?: source.loadBundled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // First launch with no connection: seed from the bundled catalog.
            if (existing.isEmpty()) source.loadBundled()
            else return@withContext RefreshResult.Failed(e.message ?: "Network error")
        }

        val entities = catalog.wallpapers.map {
            WallpaperEntity(
                id = it.id,
                title = it.title,
                author = it.author,
                category = it.category,
                tags = it.tags.joinToString(","),
                thumbUrl = it.thumbUrl,
                fullUrl = it.fullUrl,
                width = it.width,
                height = it.height,
                addedAt = it.addedAt,
            )
        }
        db.withTransaction {
            wallpapers.clearCategories()
            wallpapers.upsertCategories(
                catalog.categories.mapIndexed { i, c -> CloudCategoryEntity(c.id, c.name, i) }
            )
            wallpapers.upsertAll(entities)
        }

        if (existing.isEmpty()) return@withContext RefreshResult.Success(0, null)
        val fresh = entities.filter { it.id !in existing }.sortedByDescending { it.addedAt }
        RefreshResult.Success(fresh.size, fresh.firstOrNull())
    }

    suspend fun prefetchThumbnails(limit: Int = 60) {
        wallpapers.recentThumbs(limit).forEach { url -> runCatching { images.prefetch(url) } }
    }

    // ---- Favorites -------------------------------------------------------------------

    suspend fun toggleFavorite(item: WallpaperWithState, autoSaveOffline: Boolean) {
        val id = item.wallpaper.id
        if (item.isFavorite) {
            favorites.delete(id)
        } else {
            favorites.insert(FavoriteEntity(id, System.currentTimeMillis()))
            if (autoSaveOffline && item.localPath == null) {
                runCatching { saveOffline(item.wallpaper) }
            }
        }
    }

    // ---- Offline copies --------------------------------------------------------------

    suspend fun saveOffline(wallpaper: WallpaperEntity) {
        val file = images.saveOffline(wallpaper.id, wallpaper.fullUrl)
        offline.upsert(
            OfflineFileEntity(wallpaper.id, file.absolutePath, file.length(), System.currentTimeMillis())
        )
    }

    suspend fun removeOffline(id: String) = withContext(Dispatchers.IO) {
        offline.get(id)?.let { File(it.path).delete() }
        offline.delete(id)
    }

    fun observeOfflineBytes() = offline.observeTotalBytes()

    // ---- User categories -------------------------------------------------------------

    fun observeUserCategories() = userCategories.observeAll()
    fun observeUserCategory(id: Long) = userCategories.observe(id)
    fun observeUserCategoryIdsFor(wallpaperId: String) = userCategories.observeIdsFor(wallpaperId)

    suspend fun createUserCategory(name: String): Long =
        userCategories.insert(UserCategoryEntity(name = name, createdAt = System.currentTimeMillis()))

    suspend fun renameUserCategory(id: Long, name: String) = userCategories.rename(id, name)

    suspend fun deleteUserCategory(id: Long) = db.withTransaction {
        userCategories.clearItems(id)
        userCategories.delete(id)
    }

    suspend fun setInUserCategory(categoryId: Long, wallpaperId: String, included: Boolean) {
        if (included) {
            userCategories.addItem(UserCategoryItem(categoryId, wallpaperId, System.currentTimeMillis()))
        } else {
            userCategories.removeItem(categoryId, wallpaperId)
        }
    }

    // ---- Images for setting / sharing ------------------------------------------------

    suspend fun loadFullBitmap(item: WallpaperWithState): Bitmap? {
        val local = item.localPath?.let(::File)?.takeIf { it.exists() }
        return images.loadBitmap(local ?: item.wallpaper.fullUrl)
    }

    suspend fun prepareShareFile(item: WallpaperWithState): File =
        images.shareFile(item.wallpaper.id, item.localPath, item.wallpaper.fullUrl)
}
