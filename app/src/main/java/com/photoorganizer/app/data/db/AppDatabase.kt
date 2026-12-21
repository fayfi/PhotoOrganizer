package com.photoorganizer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.photoorganizer.app.domain.classifier.DefaultCategories

@Database(
    entities = [
        PhotoEntity::class,
        PhotoFtsEntity::class,
        CategoryDefinitionEntity::class,
        SyncHistoryEntity::class
    ],
    version = 2,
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

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN reviewStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("UPDATE photos SET reviewStatus = 'CONFIRMED' WHERE classificationSource = 'MANUAL'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_photos_reviewStatus ON photos(reviewStatus)")
                db.execSQL("ALTER TABLE category_definitions ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE category_definitions ADD COLUMN isEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "photo_organizer.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
