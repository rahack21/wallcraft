package com.wallcraft.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A wallpaper from the curated cloud catalog (cached locally for offline use). */
@Entity(tableName = "wallpapers", indices = [Index("category")])
data class WallpaperEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val category: String,
    /** Comma-separated tags, kept as text so they can be matched with LIKE. */
    val tags: String,
    val thumbUrl: String,
    val fullUrl: String,
    val width: Int,
    val height: Int,
    val addedAt: Long,
)

fun WallpaperEntity.aspectRatio(): Float =
    if (width > 0 && height > 0) width.toFloat() / height else 9f / 16f

fun WallpaperEntity.tagList(): List<String> =
    tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** A curated category that comes with the cloud catalog. */
@Entity(tableName = "cloud_categories")
data class CloudCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val wallpaperId: String,
    val addedAt: Long,
)

/** A full-quality copy saved on the device so it works with no connection. */
@Entity(tableName = "offline_files")
data class OfflineFileEntity(
    @PrimaryKey val wallpaperId: String,
    val path: String,
    val sizeBytes: Long,
    val savedAt: Long,
)

/** A category the user creates to organise their own collection. */
@Entity(tableName = "user_categories")
data class UserCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "user_category_items",
    primaryKeys = ["categoryId", "wallpaperId"],
    indices = [Index("wallpaperId")],
)
data class UserCategoryItem(
    val categoryId: Long,
    val wallpaperId: String,
    val addedAt: Long,
)

/** A wallpaper joined with the user's state for it. */
data class WallpaperWithState(
    @Embedded val wallpaper: WallpaperEntity,
    val isFavorite: Boolean,
    val localPath: String?,
)

data class UserCategoryWithCount(
    @Embedded val category: UserCategoryEntity,
    val itemCount: Int,
    val coverUrl: String?,
)
