package com.photoorganizer.app.domain.sync

import androidx.sqlite.db.SupportSQLiteDatabase
import com.photoorganizer.app.data.db.AppDatabase
import com.photoorganizer.app.data.db.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SyncMigrationAndReconcilerTest {

    @Test
    fun migration2To3AddsOriginalRelativePathAndMigratesVirtualToUnsyncedNonDestructively() {
        assertEquals(2, AppDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, AppDatabase.MIGRATION_2_3.endVersion)

        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        AppDatabase.MIGRATION_2_3.migrate(fakeDb)

        assertEquals(AppDatabase.MIGRATION_2_3_SQL, executedSql)
        assertTrue(executedSql.any { it.contains("ALTER TABLE photos ADD COLUMN originalRelativePath", ignoreCase = true) })
        assertTrue(executedSql.any { it.contains("UPDATE photos SET syncStatus = 'UNSYNCED' WHERE syncStatus = 'VIRTUAL'", ignoreCase = true) })
        assertTrue(executedSql.any { it.contains("ALTER TABLE sync_history ADD COLUMN originalRelativePath", ignoreCase = true) })
        // Must NEVER drop tables, delete rows, or mutate reviewStatus/classificationSource/isPrivateLocalOnly
        assertFalse(executedSql.any { it.contains("DROP ", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("DELETE ", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("reviewStatus", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("classificationSource", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("isPrivateLocalOnly", ignoreCase = true) })
    }

    @Test
    fun migration3To4AddsAutoConfirmedBatchIdAndIndexNonDestructively() {
        assertEquals(3, AppDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, AppDatabase.MIGRATION_3_4.endVersion)

        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        AppDatabase.MIGRATION_3_4.migrate(fakeDb)

        assertEquals(AppDatabase.MIGRATION_3_4_SQL, executedSql)
        assertTrue(executedSql.any { it.contains("ALTER TABLE photos ADD COLUMN autoConfirmedBatchId", ignoreCase = true) })
        assertTrue(executedSql.any { it.contains("index_photos_autoConfirmedBatchId", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("DROP ", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("DELETE ", ignoreCase = true) })
    }

    @Test
    fun threeStateTransitionsOnCategoryMutationsPreserveUnsyncedAndFlagOutOfSync() {
        val syncedInLife = "/storage/emulated/0/Pictures/拾光分类/生活随拍/IMG_001.jpg"

        // 1. UNSYNCED stays UNSYNCED regardless of category change
        assertEquals(
            SyncStatus.UNSYNCED,
            SyncStateReconciler.afterCategoryChange(SyncStatus.UNSYNCED, null, "学习资料")
        )
        assertEquals(
            SyncStatus.UNSYNCED,
            SyncStateReconciler.afterCategoryChange(SyncStatus.VIRTUAL, null, "学习资料")
        )

        // 2. SYNCED -> reassign to a different category -> OUT_OF_SYNC
        assertEquals(
            SyncStatus.OUT_OF_SYNC,
            SyncStateReconciler.afterCategoryChange(SyncStatus.SYNCED, syncedInLife, "学习资料")
        )

        // 3. SYNCED -> rename category ("生活随拍" -> "日常记录") -> OUT_OF_SYNC
        assertEquals(
            SyncStatus.OUT_OF_SYNC,
            SyncStateReconciler.afterCategoryChange(SyncStatus.SYNCED, syncedInLife, "日常记录")
        )

        // 4. SYNCED -> delete category (moved to "未分类") -> OUT_OF_SYNC
        assertEquals(
            SyncStatus.OUT_OF_SYNC,
            SyncStateReconciler.afterCategoryChange(SyncStatus.SYNCED, syncedInLife, "未分类")
        )

        // 5. OUT_OF_SYNC -> reassigned/renamed BACK to original synced folder -> reconciles to SYNCED
        assertEquals(
            SyncStatus.SYNCED,
            SyncStateReconciler.afterCategoryChange(SyncStatus.OUT_OF_SYNC, syncedInLife, "生活随拍")
        )

        // 6. Pending-sync helper covers UNSYNCED, OUT_OF_SYNC, and legacy VIRTUAL
        assertTrue(SyncStatus.isPendingSync(SyncStatus.UNSYNCED))
        assertTrue(SyncStatus.isPendingSync(SyncStatus.OUT_OF_SYNC))
        assertTrue(SyncStatus.isPendingSync(SyncStatus.VIRTUAL))
        assertFalse(SyncStatus.isPendingSync(SyncStatus.SYNCED))
    }

    @Test
    fun externalMoveDetectionAndResyncReconciliationHandleSameMtimeMoves() {
        // Same dateModifiedSec, moved from Pictures/拾光分类/生活随拍/ to DCIM/Camera/
        assertTrue(
            SyncStateReconciler.hasLocationChanged(
                existingFilePath = "/storage/emulated/0/Pictures/拾光分类/生活随拍/IMG_1.jpg",
                existingFolderPath = "Pictures/拾光分类/生活随拍",
                newFilePath = "/storage/emulated/0/DCIM/Camera/IMG_1.jpg",
                newFolderPath = "DCIM/Camera"
            )
        )
        // Unchanged location (only trailing slash difference) is NOT treated as moved
        assertFalse(
            SyncStateReconciler.hasLocationChanged(
                existingFilePath = "/storage/emulated/0/DCIM/Camera/IMG_1.jpg",
                existingFolderPath = "DCIM/Camera/",
                newFilePath = "/storage/emulated/0/DCIM/Camera/IMG_1.jpg",
                newFolderPath = "DCIM/Camera"
            )
        )

        // Moved externally OUTSIDE Pictures/拾光分类/ -> reset to UNSYNCED and clear syncedPath & originalRelativePath
        val movedOut = SyncStateReconciler.reconcileScannedLocation(
            existingOriginalRelativePath = "DCIM/Camera/",
            filePath = "/storage/emulated/0/DCIM/Camera/IMG_1.jpg",
            folderPath = "DCIM/Camera",
            finalMainCategory = "生活随拍"
        )
        assertEquals(SyncStatus.UNSYNCED, movedOut.syncStatus)
        assertNull(movedOut.syncedPath)
        assertNull(movedOut.originalRelativePath)

        // Still inside matching Pictures/拾光分类/<cat>/ -> SYNCED, originalRelativePath preserved
        val inMatchingSyncedDir = SyncStateReconciler.reconcileScannedLocation(
            existingOriginalRelativePath = "DCIM/Camera/",
            filePath = "/storage/emulated/0/Pictures/拾光分类/美食记录/IMG_2.jpg",
            folderPath = "Pictures/拾光分类/美食记录",
            finalMainCategory = "美食记录"
        )
        assertEquals(SyncStatus.SYNCED, inMatchingSyncedDir.syncStatus)
        assertEquals("/storage/emulated/0/Pictures/拾光分类/美食记录/IMG_2.jpg", inMatchingSyncedDir.syncedPath)
        assertEquals("DCIM/Camera/", inMatchingSyncedDir.originalRelativePath)

        // Inside Pictures/拾光分类/<otherCat>/ while Room category is different -> OUT_OF_SYNC, originalRelativePath preserved
        val inDifferentSyncedDir = SyncStateReconciler.reconcileScannedLocation(
            existingOriginalRelativePath = "DCIM/Camera/",
            filePath = "/storage/emulated/0/Pictures/拾光分类/美食记录/IMG_2.jpg",
            folderPath = "Pictures/拾光分类/美食记录",
            finalMainCategory = "旅行风景"
        )
        assertEquals(SyncStatus.OUT_OF_SYNC, inDifferentSyncedDir.syncStatus)
        assertEquals("/storage/emulated/0/Pictures/拾光分类/美食记录/IMG_2.jpg", inDifferentSyncedDir.syncedPath)
        assertEquals("DCIM/Camera/", inDifferentSyncedDir.originalRelativePath)
    }

    @Test
    fun relativePathHelpersNormalizeAndSanitizeCorrectly() {
        assertEquals(
            "Pictures/拾光分类/生活随拍/",
            SyncStateReconciler.targetRelativePathForCategory("生活随拍")
        )
        assertEquals(
            "Pictures/拾光分类/工作_学习/",
            SyncStateReconciler.targetRelativePathForCategory("工作/学习")
        )
        assertEquals(
            "DCIM/Camera/",
            SyncStateReconciler.deriveRelativePathFromFilePath("/storage/emulated/0/DCIM/Camera/IMG_001.jpg")
        )
        assertEquals(
            "Pictures/",
            SyncStateReconciler.deriveRelativePathFromFilePath("/sdcard/Pictures/test.png")
        )
        assertEquals(
            "Download/MiShare/",
            SyncStateReconciler.deriveRelativePathFromFilePath("/storage/emulated/0/Download/MiShare/a.jpg")
        )
    }
}
