package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        UserProfileEntity::class,
        WatchHistoryEntity::class,
        MediaReviewEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(StringListConverter::class)
abstract class CineVaultDatabase : RoomDatabase() {
    abstract fun cineVaultDao(): CineVaultDao

    companion object {
        @Volatile
        private var INSTANCE: CineVaultDatabase? = null

        fun getInstance(context: Context): CineVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineVaultDatabase::class.java,
                    "cinevault_local.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
