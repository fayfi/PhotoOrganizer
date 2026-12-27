package com.photoorganizer.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class MainCategoryStats(
    val mainCategory: String,
    val totalCount: Int,
    val pendingSyncCount: Int
)

data class SubCategoryStats(
    val subCategory: String,
    val count: Int
)

data class IndexedPhotoStamp(
    val mediaId: Long,
    val filePath: String,
    val folderPath: String,
    val lastAnalyzedModifiedSec: Long,
    val syncStatus: String
)

data class SyncBatchSummary(
    val batchId: String,
    val itemCount: Int,
    val timestampMs: Long,
    val isReverted: Boolean
)

@Dao
interface PhotoDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: PhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(photos: List<PhotoEntity>)

    @Update
    suspend fun update(photo: PhotoEntity)

    @Query("SELECT * FROM photos ORDER BY dateTakenMs DESC")
    fun observeAllPhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos ORDER BY dateTakenMs DESC")
    suspend fun getAllPhotosOnce(): List<PhotoEntity>

    @Query("SELECT DISTINCT mainCategory FROM photos")
    suspend fun getDistinctMainCategories(): List<String>

    @Query("SELECT COUNT(*) FROM photos")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL')")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL') AND reviewStatus IN ('CONFIRMED', 'AUTO_CONFIRMED')")
    fun observeConfirmedPendingSyncCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE syncStatus = 'OUT_OF_SYNC' AND reviewStatus IN ('CONFIRMED', 'AUTO_CONFIRMED')")
    fun observeConfirmedOutOfSyncCount(): Flow<Int>

    @Query("SELECT mediaId, filePath, folderPath, lastAnalyzedModifiedSec, syncStatus FROM photos")
    suspend fun getAllIndexedStamps(): List<IndexedPhotoStamp>

    @Query(
        """
        SELECT mainCategory,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL') THEN 1 ELSE 0 END) AS pendingSyncCount
        FROM photos
        GROUP BY mainCategory
        """
    )
    fun observeMainCategoryStats(): Flow<List<MainCategoryStats>>

    @Query("SELECT * FROM photos WHERE mainCategory = :mainCategory ORDER BY dateTakenMs DESC")
    suspend fun getByMainCategoryOnce(mainCategory: String): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE mainCategory = :mainCategory ORDER BY dateTakenMs DESC")
    fun observeByMainCategory(mainCategory: String): Flow<List<PhotoEntity>>

    @Query(
        """
        SELECT subCategory, COUNT(*) AS count
        FROM photos
        WHERE mainCategory = :mainCategory
        GROUP BY subCategory
        ORDER BY count DESC
        """
    )
    fun observeSubCategoryStats(mainCategory: String): Flow<List<SubCategoryStats>>

    @Query("SELECT * FROM photos WHERE mainCategory = :mainCategory ORDER BY dateTakenMs DESC LIMIT :limit")
    suspend fun getSamplePhotosForCategory(mainCategory: String, limit: Int = 4): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getById(mediaId: Long): PhotoEntity?

    @Query("SELECT * FROM photos WHERE mediaId = :mediaId LIMIT 1")
    fun observeById(mediaId: Long): Flow<PhotoEntity?>

    @Query("SELECT * FROM photos WHERE md5Hash = :md5Hash LIMIT 1")
    suspend fun findFirstByMd5(md5Hash: String): PhotoEntity?

    /**
     * Combines Room FTS4 (indexed with CJK unigrams + bigrams) and LIKE substring matching
     * across OCR text, filename, source app, main category, and subcategory.
     */
    @Query(
        """
        SELECT p.* FROM photos p
        WHERE p.rowid IN (
            SELECT docid FROM photos_fts WHERE photos_fts MATCH :ftsQuery
        )
           OR p.ocrText LIKE '%' || :rawQuery || '%'
           OR p.fileName LIKE '%' || :rawQuery || '%'
           OR COALESCE(p.sourceAppLabel, '') LIKE '%' || :rawQuery || '%'
           OR p.mainCategory LIKE '%' || :rawQuery || '%'
           OR p.subCategory LIKE '%' || :rawQuery || '%'
        ORDER BY p.dateTakenMs DESC
        LIMIT 300
        """
    )
    fun searchWithFts(ftsQuery: String, rawQuery: String): Flow<List<PhotoEntity>>

    @Query(
        """
        SELECT * FROM photos
        WHERE ocrText LIKE '%' || :rawQuery || '%'
           OR fileName LIKE '%' || :rawQuery || '%'
           OR COALESCE(sourceAppLabel, '') LIKE '%' || :rawQuery || '%'
           OR mainCategory LIKE '%' || :rawQuery || '%'
           OR subCategory LIKE '%' || :rawQuery || '%'
        ORDER BY dateTakenMs DESC
        LIMIT 300
        """
    )
    fun searchLikeOnly(rawQuery: String): Flow<List<PhotoEntity>>

    @Query(
        """
        SELECT * FROM photos
        WHERE isPrivateLocalOnly = 0
          AND classificationSource != 'MANUAL'
          AND classificationSource != 'CLOUD_SHEET'
          AND confidence < :threshold
        ORDER BY confidence ASC
        LIMIT :limit
        """
    )
    suspend fun getCloudFallbackCandidates(threshold: Float, limit: Int = 64): List<PhotoEntity>

    @Query(
        """
        SELECT * FROM photos
        WHERE isPrivateLocalOnly = 0
          AND classificationSource != 'MANUAL'
          AND (reviewStatus = 'PENDING' OR confidence < :threshold)
        ORDER BY confidence ASC, dateTakenMs DESC
        LIMIT :limit
        """
    )
    suspend fun getAutoClusterCandidates(threshold: Float, limit: Int = 16): List<PhotoEntity>

    @Query(
        """
        SELECT COUNT(*) FROM photos
        WHERE isPrivateLocalOnly = 0
          AND classificationSource != 'MANUAL'
          AND classificationSource != 'CLOUD_SHEET'
          AND confidence < :threshold
        """
    )
    fun observeCloudCandidateCount(threshold: Float): Flow<Int>

    @Query("SELECT * FROM photos WHERE syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL') ORDER BY dateTakenMs DESC")
    suspend fun getPendingSyncPhotos(): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL') AND reviewStatus IN ('CONFIRMED', 'AUTO_CONFIRMED') ORDER BY dateTakenMs DESC")
    suspend fun getConfirmedPendingSyncPhotos(): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE syncStatus IN ('UNSYNCED', 'OUT_OF_SYNC', 'VIRTUAL') AND mainCategory = :mainCategory ORDER BY dateTakenMs DESC")
    suspend fun getPendingSyncPhotosForCategory(mainCategory: String): List<PhotoEntity>

    @Query("DELETE FROM photos WHERE mediaId IN (:mediaIds)")
    suspend fun deleteByIds(mediaIds: List<Long>)

    @Query(
        """
        UPDATE photos
        SET mainCategory = :mainCategory,
            subCategory = :subCategory,
            confidence = 1.0,
            classificationSource = 'MANUAL',
            classificationReason = '用户手动分类',
            ocrSearchTokens = :searchTokens,
            reviewStatus = 'CONFIRMED',
            autoConfirmedBatchId = NULL,
            syncStatus = :syncStatus
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateManualCategory(
        mediaId: Long,
        mainCategory: String,
        subCategory: String,
        searchTokens: String,
        syncStatus: String
    )

    @Query(
        """
        UPDATE photos
        SET subCategory = :subCategory,
            ocrSearchTokens = :searchTokens
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateSubTag(
        mediaId: Long,
        subCategory: String,
        searchTokens: String
    )

    @Query(
        """
        UPDATE photos
        SET reviewStatus = :status,
            autoConfirmedBatchId = CASE WHEN :status = 'AUTO_CONFIRMED' THEN autoConfirmedBatchId ELSE NULL END
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateReviewStatus(mediaId: Long, status: String)

    @Query(
        """
        UPDATE photos
        SET reviewStatus = 'CONFIRMED',
            autoConfirmedBatchId = NULL
        WHERE reviewStatus = 'PENDING'
          AND confidence >= :minConfidence
          AND mainCategory NOT IN ('未分类', '其他')
        """
    )
    suspend fun confirmRecommendedPending(minConfidence: Float = 0.60f): Int

    @Query(
        """
        UPDATE photos
        SET reviewStatus = 'PENDING',
            autoConfirmedBatchId = NULL
        WHERE reviewStatus = 'AUTO_CONFIRMED'
          AND autoConfirmedBatchId = :batchId
        """
    )
    suspend fun revertAutoConfirmedBatch(batchId: String): Int

    @Query(
        """
        UPDATE photos
        SET mainCategory = :newMain,
            syncStatus = CASE
                WHEN syncStatus = 'SYNCED' AND mainCategory != :newMain THEN 'OUT_OF_SYNC'
                ELSE syncStatus
            END
        WHERE mainCategory = :oldMain
        """
    )
    suspend fun renameMainCategory(oldMain: String, newMain: String)

    @Query(
        """
        UPDATE photos
        SET mainCategory = '未分类',
            subCategory = '',
            reviewStatus = 'PENDING',
            autoConfirmedBatchId = NULL,
            syncStatus = CASE
                WHEN syncStatus = 'SYNCED' THEN 'OUT_OF_SYNC'
                ELSE syncStatus
            END
        WHERE mainCategory = :mainCategory
        """
    )
    suspend fun moveCategoryPhotosToPending(mainCategory: String)

    @Query("UPDATE photos SET isPrivateLocalOnly = :isPrivate, privacyReason = :reason WHERE mediaId = :mediaId")
    suspend fun updatePrivacyFlag(mediaId: Long, isPrivate: Boolean, reason: String?)

    @Query(
        """
        UPDATE photos
        SET syncStatus = :status,
            filePath = :newPath,
            syncedPath = :syncedPath,
            folderPath = :newFolder,
            fileName = :newFileName,
            originalRelativePath = :originalRelativePath,
            dateModifiedSec = :dateModifiedSec,
            lastAnalyzedModifiedSec = :lastAnalyzedModifiedSec
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateSyncLocation(
        mediaId: Long,
        status: String,
        newPath: String,
        syncedPath: String?,
        newFolder: String,
        newFileName: String,
        originalRelativePath: String?,
        dateModifiedSec: Long,
        lastAnalyzedModifiedSec: Long
    )

    @Query(
        """
        UPDATE photos
        SET filePath = :newPath,
            contentUri = :contentUri,
            fileName = :fileName,
            folderPath = :newFolder,
            syncStatus = :syncStatus,
            syncedPath = :syncedPath,
            originalRelativePath = :originalRelativePath
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateExternalLocation(
        mediaId: Long,
        newPath: String,
        contentUri: String,
        fileName: String,
        newFolder: String,
        syncStatus: String,
        syncedPath: String?,
        originalRelativePath: String?
    )
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category_definitions ORDER BY mainOrder ASC, subOrder ASC")
    fun observeAll(): Flow<List<CategoryDefinitionEntity>>

    @Query("SELECT * FROM category_definitions ORDER BY mainOrder ASC, subOrder ASC")
    suspend fun getAllOnce(): List<CategoryDefinitionEntity>

    @Query("SELECT COUNT(*) FROM category_definitions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryDefinitionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CategoryDefinitionEntity>)

    @Query("DELETE FROM category_definitions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM category_definitions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM category_definitions WHERE mainCategory = :mainCategory")
    suspend fun deleteByMainCategory(mainCategory: String)

    @Query("UPDATE category_definitions SET mainCategory = :newMain WHERE mainCategory = :oldMain")
    suspend fun renameMainCategory(oldMain: String, newMain: String)

    @Query("UPDATE category_definitions SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE category_definitions SET isEnabled = :enabled WHERE mainCategory = :mainCategory")
    suspend fun setMainCategoryEnabled(mainCategory: String, enabled: Boolean)

    @Query("DELETE FROM category_definitions WHERE isUserCustom = 0")
    suspend fun deleteBuiltInCategories()
}

@Dao
interface SyncHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<SyncHistoryEntity>)

    @Query("SELECT * FROM sync_history WHERE batchId = :batchId AND isReverted = 0")
    suspend fun getActiveByBatch(batchId: String): List<SyncHistoryEntity>

    @Query("UPDATE sync_history SET isReverted = 1 WHERE batchId = :batchId")
    suspend fun markBatchReverted(batchId: String)

    @Query("UPDATE sync_history SET isReverted = 1 WHERE id IN (:recordIds)")
    suspend fun markRecordsReverted(recordIds: List<Long>)

    @Query(
        """
        SELECT batchId,
               COUNT(*) AS itemCount,
               MAX(timestampMs) AS timestampMs,
               MIN(isReverted) AS isReverted
        FROM sync_history
        GROUP BY batchId
        ORDER BY timestampMs DESC
        LIMIT 30
        """
    )
    fun observeBatches(): Flow<List<SyncBatchSummary>>

    @Query(
        """
        SELECT batchId FROM sync_history
        WHERE isReverted = 0
        ORDER BY timestampMs DESC
        LIMIT 1
        """
    )
    suspend fun getLatestActiveBatchId(): String?
}
