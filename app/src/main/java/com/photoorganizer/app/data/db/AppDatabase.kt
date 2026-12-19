package com.photoorganizer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.photoorganizer.app.domain.classifier.DefaultCategories

@Database(
    entities = [
        PhotoEntity::class,
        PhotoFtsEntity::class,
        CategoryDefinitionEntity::class,
        SyncHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun photoDao(): PhotoDao
    abstract fun categoryDao(): CategoryDao
    abstract fun syncHistoryDao(): SyncHistoryDao

    suspend fun ensureDefaultCategoriesSeeded() {
        val dao = categoryDao()
        if (dao.count() == 0) {
            dao.upsertAll(DefaultCategories.DEFAULT_RULES.map { CategoryDefinitionEntity.fromRule(it) })
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "photo_organizer.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
