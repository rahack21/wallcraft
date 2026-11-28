package com.wallcraft.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WallpaperEntity::class,
        CloudCategoryEntity::class,
        FavoriteEntity::class,
        OfflineFileEntity::class,
        UserCategoryEntity::class,
        UserCategoryItem::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wallpaperDao(): WallpaperDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun offlineDao(): OfflineDao
    abstract fun userCategoryDao(): UserCategoryDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "wallcraft.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
