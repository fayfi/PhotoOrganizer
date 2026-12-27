package com.photoorganizer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.photoorganizer.app.domain.classifier.CategoryTaxonomyHelper
import com.photoorganizer.app.domain.classifier.DefaultCategories

@Database(
    entities = [
        PhotoEntity::class,
        PhotoFtsEntity::class,
        CategoryDefinitionEntity::class,
        SyncHistoryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun photoDao(): PhotoDao
    abstract fun categoryDao(): CategoryDao
    abstract fun syncHistoryDao(): SyncHistoryDao

    suspend fun ensureDefaultCategoriesSeeded() {
        val dao = categoryDao()
        val existing = dao.getAllOnce()
        val usedMains = if (existing.isNotEmpty()) {
            photoDao().getDistinctMainCategories().toSet()
        } else {
            emptySet()
        }
        val plan = CategoryTaxonomyHelper.planLegacyBuiltInUpgrade(
            existingRules = existing.map { it.toRule() },
            usedPhotoMainCategories = usedMains
        )
        if (!plan.shouldUpgrade) return
        if (plan.deleteRuleIds.isNotEmpty()) {
            dao.deleteByIds(plan.deleteRuleIds)
        }
        if (plan.upsertRules.isNotEmpty()) {
            dao.upsertAll(plan.upsertRules.map { CategoryDefinitionEntity.fromRule(it) })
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

        val MIGRATION_2_3_SQL: List<String> = listOf(
            "ALTER TABLE photos ADD COLUMN originalRelativePath TEXT DEFAULT NULL",
            "UPDATE photos SET syncStatus = 'UNSYNCED' WHERE syncStatus = 'VIRTUAL'",
            "ALTER TABLE sync_history ADD COLUMN originalRelativePath TEXT DEFAULT NULL"
        )

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_SQL.forEach { sql -> db.execSQL(sql) }
            }
        }

        val MIGRATION_3_4_SQL: List<String> = listOf(
            "ALTER TABLE photos ADD COLUMN autoConfirmedBatchId TEXT DEFAULT NULL",
            "CREATE INDEX IF NOT EXISTS index_photos_autoConfirmedBatchId ON photos(autoConfirmedBatchId)"
        )

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4_SQL.forEach { sql -> db.execSQL(sql) }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "photo_organizer.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
