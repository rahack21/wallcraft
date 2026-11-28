package com.wallcraft.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val WITH_STATE = """
    SELECT w.*, (f.wallpaperId IS NOT NULL) AS isFavorite, o.path AS localPath
    FROM wallpapers w
    LEFT JOIN favorites f ON f.wallpaperId = w.id
    LEFT JOIN offline_files o ON o.wallpaperId = w.id
"""

@Dao
interface WallpaperDao {

    @Query(
        WITH_STATE + """
        WHERE (:category IS NULL OR w.category = :category)
          AND (:favoritesOnly = 0 OR f.wallpaperId IS NOT NULL)
          AND (:savedOnly = 0 OR o.path IS NOT NULL)
          AND (:collectionId IS NULL OR w.id IN
                (SELECT wallpaperId FROM user_category_items WHERE categoryId = :collectionId))
          AND (:query = ''
                OR w.title LIKE '%' || :query || '%'
                OR w.tags LIKE '%' || :query || '%'
                OR w.author LIKE '%' || :query || '%'
                OR w.category LIKE '%' || :query || '%')
        ORDER BY CASE WHEN :favoritesOnly = 1 THEN f.addedAt ELSE w.addedAt END DESC
        """
    )
    fun observe(
        query: String,
        category: String?,
        favoritesOnly: Boolean,
        savedOnly: Boolean,
        collectionId: Long?,
    ): Flow<List<WallpaperWithState>>

    @Query("$WITH_STATE WHERE w.id = :id")
    fun observeOne(id: String): Flow<WallpaperWithState?>

    @Query("SELECT * FROM wallpapers WHERE id = :id")
    suspend fun get(id: String): WallpaperEntity?

    @Query("SELECT id FROM wallpapers")
    suspend fun allIds(): List<String>

    @Query("SELECT thumbUrl FROM wallpapers ORDER BY addedAt DESC LIMIT :limit")
    suspend fun recentThumbs(limit: Int): List<String>

    @Upsert
    suspend fun upsertAll(items: List<WallpaperEntity>)

    @Query("SELECT * FROM cloud_categories ORDER BY sortOrder")
    fun observeCategories(): Flow<List<CloudCategoryEntity>>

    @Upsert
    suspend fun upsertCategories(items: List<CloudCategoryEntity>)

    @Query("DELETE FROM cloud_categories")
    suspend fun clearCategories()
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE wallpaperId = :id")
    suspend fun delete(id: String)
}

@Dao
interface OfflineDao {
    @Upsert
    suspend fun upsert(item: OfflineFileEntity)

    @Query("SELECT * FROM offline_files WHERE wallpaperId = :id")
    suspend fun get(id: String): OfflineFileEntity?

    @Query("DELETE FROM offline_files WHERE wallpaperId = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM offline_files")
    fun observeTotalBytes(): Flow<Long>
}

@Dao
interface UserCategoryDao {
    @Query(
        """
        SELECT c.*,
          (SELECT COUNT(*) FROM user_category_items i WHERE i.categoryId = c.id) AS itemCount,
          (SELECT w.thumbUrl FROM user_category_items i JOIN wallpapers w ON w.id = i.wallpaperId
             WHERE i.categoryId = c.id ORDER BY i.addedAt DESC LIMIT 1) AS coverUrl
        FROM user_categories c
        ORDER BY c.createdAt DESC
        """
    )
    fun observeAll(): Flow<List<UserCategoryWithCount>>

    @Query("SELECT * FROM user_categories WHERE id = :id")
    fun observe(id: Long): Flow<UserCategoryEntity?>

    @Query("SELECT categoryId FROM user_category_items WHERE wallpaperId = :wallpaperId")
    fun observeIdsFor(wallpaperId: String): Flow<List<Long>>

    @Insert
    suspend fun insert(category: UserCategoryEntity): Long

    @Query("UPDATE user_categories SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM user_categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM user_category_items WHERE categoryId = :id")
    suspend fun clearItems(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItem(item: UserCategoryItem)

    @Query("DELETE FROM user_category_items WHERE categoryId = :categoryId AND wallpaperId = :wallpaperId")
    suspend fun removeItem(categoryId: Long, wallpaperId: String)
}
