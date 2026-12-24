package com.photoorganizer.app.domain.sync

import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import com.photoorganizer.app.data.db.AppDatabase
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncHistoryEntity
import com.photoorganizer.app.data.db.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SyncActionResult(
    val successCount: Int,
    val failedCount: Int,
    val batchId: String? = null,
    val message: String,
    val pendingWriteConsentUris: List<Uri> = emptyList()
)

data class TrashPreparationResult(
    val pendingIntent: PendingIntent?,
    val requestedMediaIds: List<Long>,
    val alreadyMissingCleanedCount: Int,
    val message: String? = null
)

private data class MediaStoreRow(
    val mediaId: Long,
    val contentUri: Uri,
    val displayName: String,
    val dataPath: String,
    val relativePath: String,
    val dateModifiedSec: Long
)

/**
 * Handles safe 1-level album sync (Pictures/拾光分类/<一级大类名称>/),
 * one-click undo sync via sync_history, and safe system-trash deletion.
 *
 * On Android 10+ (API 29+), sync & undo update MediaStore RELATIVE_PATH in-place
 * to preserve _ID, DATE_ADDED, and DATE_TAKEN without breaking gallery timelines
 * or Room primary keys.
 *
 * On Android 11+ (API 30+), write operations run silently with MANAGE_EXTERNAL_STORAGE
 * or fall back to a SINGLE unified batch MediaStore.createWriteRequest (never per-photo
 * RecoverableSecurityException prompts); cleanup deletion uses MediaStore.createTrashRequest
 * (30-day recoverable system trash) rather than irreversible File.delete().
 */
class AlbumSyncManager(
    private val context: Context,
    private val database: AppDatabase
) {
    private val tag = "AlbumSyncManager"
    private val rootAlbumFolderName = SyncStateReconciler.ROOT_ALBUM_FOLDER

    suspend fun syncToSystemAlbums(
        mainCategoryFilter: String? = null,
        confirmedOnly: Boolean = false,
        skipPermissionPrecheck: Boolean = false
    ): SyncActionResult = withContext(Dispatchers.IO) {
        val photoDao = database.photoDao()
        val historyDao = database.syncHistoryDao()

        val targets = when {
            !mainCategoryFilter.isNullOrBlank() -> photoDao.getPendingSyncPhotosForCategory(mainCategoryFilter)
            confirmedOnly -> photoDao.getConfirmedPendingSyncPhotos()
            else -> photoDao.getPendingSyncPhotos()
        }

        if (targets.isEmpty()) {
            return@withContext SyncActionResult(0, 0, null, "当前照片均已同步至系统相册")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@withContext syncInPlaceViaMediaStore(
                targets = targets,
                skipPermissionPrecheck = skipPermissionPrecheck,
                photoDao = photoDao,
                historyDao = historyDao
            )
        }

        syncLegacyFileMove(
            targets = targets,
            photoDao = photoDao,
            historyDao = historyDao
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun syncInPlaceViaMediaStore(
        targets: List<PhotoEntity>,
        skipPermissionPrecheck: Boolean,
        photoDao: com.photoorganizer.app.data.db.PhotoDao,
        historyDao: com.photoorganizer.app.data.db.SyncHistoryDao
    ): SyncActionResult {
        // On Android 11+, if MANAGE_EXTERNAL_STORAGE is not granted and we haven't asked yet,
        // batch-collect all target URIs upfront for ONE single MediaStore.createWriteRequest.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !skipPermissionPrecheck &&
            !Environment.isExternalStorageManager()
        ) {
            val urisNeedingMove = targets.mapNotNull { photo ->
                val row = queryMediaStoreRow(photo.mediaId) ?: return@mapNotNull null
                val targetRel = SyncStateReconciler.targetRelativePathForCategory(photo.mainCategory)
                if (SyncStateReconciler.normalizeRelativePath(row.relativePath)
                        .equals(targetRel, ignoreCase = true)
                ) {
                    null
                } else {
                    row.contentUri
                }
            }
            if (urisNeedingMove.isNotEmpty()) {
                return SyncActionResult(
                    successCount = 0,
                    failedCount = 0,
                    batchId = null,
                    message = "",
                    pendingWriteConsentUris = urisNeedingMove
                )
            }
        }

        val batchId = "batch_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val nowMs = System.currentTimeMillis()
        val historyRecords = mutableListOf<SyncHistoryEntity>()

        var successCount = 0
        var failedCount = 0

        for ((index, photo) in targets.withIndex()) {
            val row = queryMediaStoreRow(photo.mediaId)
            if (row == null) {
                failedCount++
                continue
            }

            val targetRelPath = SyncStateReconciler.targetRelativePathForCategory(photo.mainCategory)
            val currentRelNorm = SyncStateReconciler.normalizeRelativePath(row.relativePath)
            val trueOriginalRelPath = photo.originalRelativePath?.takeIf { it.isNotBlank() }
                ?: currentRelNorm.takeIf { !SyncStateReconciler.isInsideSyncedRoot(row.dataPath, it) }
                ?: SyncStateReconciler.deriveRelativePathFromFilePath(photo.filePath)

            // Already physically in target album folder -> just reconcile Room ledger
            if (currentRelNorm.equals(targetRelPath, ignoreCase = true)) {
                photoDao.updateSyncLocation(
                    mediaId = photo.mediaId,
                    status = SyncStatus.SYNCED,
                    newPath = row.dataPath,
                    syncedPath = row.dataPath,
                    newFolder = SyncStateReconciler.folderPathFromRelativePath(row.relativePath),
                    newFileName = row.displayName,
                    originalRelativePath = trueOriginalRelPath,
                    dateModifiedSec = row.dateModifiedSec,
                    lastAnalyzedModifiedSec = row.dateModifiedSec
                )
                successCount++
                continue
            }

            val resolvedDisplayName = resolveUniqueDisplayNameInRelativePath(
                targetRelativePath = targetRelPath,
                desiredName = row.displayName,
                excludeMediaId = photo.mediaId
            )

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.RELATIVE_PATH, targetRelPath)
                if (resolvedDisplayName != row.displayName) {
                    put(MediaStore.Images.Media.DISPLAY_NAME, resolvedDisplayName)
                }
            }

            val updatedRows = try {
                context.contentResolver.update(row.contentUri, values, null, null)
            } catch (sec: SecurityException) {
                // On Android 11+, NEVER prompt per-photo. Abort loop and request ONE unified batch write consent.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !skipPermissionPrecheck) {
                    if (historyRecords.isNotEmpty()) {
                        historyDao.insertAll(historyRecords)
                    }
                    val remainingUris = targets.drop(index).mapNotNull { remaining ->
                        queryMediaStoreRow(remaining.mediaId)?.contentUri
                    }
                    if (remainingUris.isNotEmpty()) {
                        return SyncActionResult(
                            successCount = successCount,
                            failedCount = failedCount,
                            batchId = if (successCount > 0) batchId else null,
                            message = "",
                            pendingWriteConsentUris = remainingUris
                        )
                    }
                }
                Log.w(tag, "SecurityException updating RELATIVE_PATH for mediaId=${photo.mediaId}", sec)
                failedCount++
                continue
            } catch (ex: Exception) {
                Log.w(tag, "Failed updating RELATIVE_PATH for mediaId=${photo.mediaId}", ex)
                failedCount++
                continue
            }

            if (updatedRows <= 0) {
                failedCount++
                continue
            }

            // Re-query the SAME MediaStore row to obtain exact updated DATA / RELATIVE_PATH / DISPLAY_NAME.
            // Do NOT call MediaScannerConnection.scanFile so _ID, DATE_ADDED, and DATE_TAKEN remain untouched.
            val updatedRow = queryMediaStoreRow(photo.mediaId)
            val finalPath = updatedRow?.dataPath ?: File(
                File(Environment.getExternalStorageDirectory(), targetRelPath.trimEnd('/')),
                resolvedDisplayName
            ).absolutePath
            val finalFolder = SyncStateReconciler.folderPathFromRelativePath(
                updatedRow?.relativePath ?: targetRelPath
            )
            val finalName = updatedRow?.displayName ?: resolvedDisplayName
            val finalDateMod = updatedRow?.dateModifiedSec ?: photo.dateModifiedSec

            photoDao.updateSyncLocation(
                mediaId = photo.mediaId,
                status = SyncStatus.SYNCED,
                newPath = finalPath,
                syncedPath = finalPath,
                newFolder = finalFolder,
                newFileName = finalName,
                originalRelativePath = trueOriginalRelPath,
                dateModifiedSec = finalDateMod,
                lastAnalyzedModifiedSec = finalDateMod
            )

            historyRecords.add(
                SyncHistoryEntity(
                    batchId = batchId,
                    mediaId = photo.mediaId,
                    originalPath = row.dataPath,
                    originalRelativePath = trueOriginalRelPath ?: currentRelNorm,
                    syncedPath = finalPath,
                    mainCategory = photo.mainCategory,
                    timestampMs = nowMs,
                    isReverted = false
                )
            )
            successCount++
        }

        if (historyRecords.isNotEmpty()) {
            historyDao.insertAll(historyRecords)
        }

        val msg = buildString {
            append("已同步 $successCount 张照片至 Pictures/$rootAlbumFolderName/<一级大类>/")
            if (failedCount > 0) append("（$failedCount 张失败，请检查存储权限或文件是否存在）")
        }
        return SyncActionResult(successCount, failedCount, if (successCount > 0) batchId else null, msg)
    }

    private suspend fun syncLegacyFileMove(
        targets: List<PhotoEntity>,
        photoDao: com.photoorganizer.app.data.db.PhotoDao,
        historyDao: com.photoorganizer.app.data.db.SyncHistoryDao
    ): SyncActionResult {
        @Suppress("DEPRECATION")
        val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val batchId = "batch_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val nowMs = System.currentTimeMillis()
        val historyRecords = mutableListOf<SyncHistoryEntity>()
        val pathsToScan = mutableListOf<String>()

        var successCount = 0
        var failedCount = 0

        for (photo in targets) {
            val srcFile = File(photo.filePath)
            if (!srcFile.exists()) {
                failedCount++
                continue
            }

            val safeCategoryName = SyncStateReconciler.sanitizeFolderName(photo.mainCategory)
            val destDir = File(File(picturesRoot, rootAlbumFolderName), safeCategoryName)
            if (!destDir.exists() && !destDir.mkdirs()) {
                failedCount++
                continue
            }

            val destFile = resolveNonCollidingFile(destDir, srcFile.name)
            val moved = moveFileSafely(srcFile, destFile)
            if (!moved) {
                failedCount++
                continue
            }

            val trueOriginalRelPath = photo.originalRelativePath?.takeIf { it.isNotBlank() }
                ?: SyncStateReconciler.deriveRelativePathFromFilePath(photo.filePath)
            val newFolder = "Pictures/$rootAlbumFolderName/$safeCategoryName"
            val newModSec = (destFile.lastModified() / 1000L).takeIf { it > 0L } ?: photo.dateModifiedSec

            photoDao.updateSyncLocation(
                mediaId = photo.mediaId,
                status = SyncStatus.SYNCED,
                newPath = destFile.absolutePath,
                syncedPath = destFile.absolutePath,
                newFolder = newFolder,
                newFileName = destFile.name,
                originalRelativePath = trueOriginalRelPath,
                dateModifiedSec = newModSec,
                lastAnalyzedModifiedSec = newModSec
            )

            historyRecords.add(
                SyncHistoryEntity(
                    batchId = batchId,
                    mediaId = photo.mediaId,
                    originalPath = photo.filePath,
                    originalRelativePath = trueOriginalRelPath,
                    syncedPath = destFile.absolutePath,
                    mainCategory = photo.mainCategory,
                    timestampMs = nowMs,
                    isReverted = false
                )
            )
            pathsToScan.add(photo.filePath)
            pathsToScan.add(destFile.absolutePath)
            successCount++
        }

        if (historyRecords.isNotEmpty()) {
            historyDao.insertAll(historyRecords)
        }
        refreshMediaScanner(pathsToScan)

        val msg = buildString {
            append("已同步 $successCount 张照片至 Pictures/$rootAlbumFolderName/<一级大类>/")
            if (failedCount > 0) append("（$failedCount 张失败，请确认已开启存储权限）")
        }
        return SyncActionResult(successCount, failedCount, if (successCount > 0) batchId else null, msg)
    }

    suspend fun undoSyncBatch(
        batchId: String? = null,
        skipPermissionPrecheck: Boolean = false
    ): SyncActionResult = withContext(Dispatchers.IO) {
        val photoDao = database.photoDao()
        val historyDao = database.syncHistoryDao()

        val targetBatchId = batchId ?: historyDao.getLatestActiveBatchId()
            ?: return@withContext SyncActionResult(0, 0, null, "暂无可撤销的同步记录")

        val records = historyDao.getActiveByBatch(targetBatchId)
        if (records.isEmpty()) {
            return@withContext SyncActionResult(0, 0, targetBatchId, "该批次已经撤销过")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@withContext undoInPlaceViaMediaStore(
                targetBatchId = targetBatchId,
                records = records,
                skipPermissionPrecheck = skipPermissionPrecheck,
                photoDao = photoDao,
                historyDao = historyDao
            )
        }

        undoLegacyFileMove(
            targetBatchId = targetBatchId,
            records = records,
            photoDao = photoDao,
            historyDao = historyDao
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun undoInPlaceViaMediaStore(
        targetBatchId: String,
        records: List<SyncHistoryEntity>,
        skipPermissionPrecheck: Boolean,
        photoDao: com.photoorganizer.app.data.db.PhotoDao,
        historyDao: com.photoorganizer.app.data.db.SyncHistoryDao
    ): SyncActionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !skipPermissionPrecheck &&
            !Environment.isExternalStorageManager()
        ) {
            val uris = records.mapNotNull { rec -> queryMediaStoreRow(rec.mediaId)?.contentUri }
            if (uris.isNotEmpty()) {
                return SyncActionResult(
                    successCount = 0,
                    failedCount = 0,
                    batchId = targetBatchId,
                    message = "",
                    pendingWriteConsentUris = uris
                )
            }
        }

        val revertedRecordIds = mutableListOf<Long>()
        var restored = 0
        var failed = 0

        for ((index, rec) in records.withIndex()) {
            val row = queryMediaStoreRow(rec.mediaId)
            if (row == null) {
                failed++
                continue
            }

            val photoEntity = photoDao.getById(rec.mediaId)
            val targetOriginalRelPath = (
                rec.originalRelativePath?.takeIf { it.isNotBlank() }
                    ?: photoEntity?.originalRelativePath?.takeIf { it.isNotBlank() }
                    ?: SyncStateReconciler.deriveRelativePathFromFilePath(rec.originalPath)
                )?.let { SyncStateReconciler.normalizeRelativePath(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Pictures/"

            val currentRelNorm = SyncStateReconciler.normalizeRelativePath(row.relativePath)
            if (!currentRelNorm.equals(targetOriginalRelPath, ignoreCase = true)) {
                val resolvedName = resolveUniqueDisplayNameInRelativePath(
                    targetRelativePath = targetOriginalRelPath,
                    desiredName = row.displayName,
                    excludeMediaId = rec.mediaId
                )
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.RELATIVE_PATH, targetOriginalRelPath)
                    if (resolvedName != row.displayName) {
                        put(MediaStore.Images.Media.DISPLAY_NAME, resolvedName)
                    }
                }
                val updatedRows = try {
                    context.contentResolver.update(row.contentUri, values, null, null)
                } catch (sec: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !skipPermissionPrecheck) {
                        if (revertedRecordIds.isNotEmpty()) {
                            historyDao.markRecordsReverted(revertedRecordIds)
                        }
                        val remainingUris = records.drop(index).mapNotNull { r ->
                            queryMediaStoreRow(r.mediaId)?.contentUri
                        }
                        if (remainingUris.isNotEmpty()) {
                            return SyncActionResult(
                                successCount = restored,
                                failedCount = failed,
                                batchId = targetBatchId,
                                message = "",
                                pendingWriteConsentUris = remainingUris
                            )
                        }
                    }
                    Log.w(tag, "SecurityException undoing sync for mediaId=${rec.mediaId}", sec)
                    failed++
                    continue
                } catch (ex: Exception) {
                    Log.w(tag, "Failed undoing sync for mediaId=${rec.mediaId}", ex)
                    failed++
                    continue
                }

                if (updatedRows <= 0) {
                    failed++
                    continue
                }
            }

            val updatedRow = queryMediaStoreRow(rec.mediaId)
            val restoredPath = updatedRow?.dataPath ?: rec.originalPath
            val restoredFolder = SyncStateReconciler.folderPathFromRelativePath(
                updatedRow?.relativePath ?: targetOriginalRelPath
            )
            val restoredName = updatedRow?.displayName ?: row.displayName
            val restoredDateMod = updatedRow?.dateModifiedSec ?: photoEntity?.dateModifiedSec ?: 0L

            photoDao.updateSyncLocation(
                mediaId = rec.mediaId,
                status = SyncStatus.UNSYNCED,
                newPath = restoredPath,
                syncedPath = null,
                newFolder = restoredFolder,
                newFileName = restoredName,
                originalRelativePath = null,
                dateModifiedSec = restoredDateMod,
                lastAnalyzedModifiedSec = restoredDateMod
            )
            revertedRecordIds.add(rec.id)
            restored++
        }

        // Only mark successfully restored records as reverted so failed items remain retryable.
        if (revertedRecordIds.isNotEmpty()) {
            historyDao.markRecordsReverted(revertedRecordIds)
        }

        val msg = buildString {
            append("已撤销同步，恢复 $restored 张照片回原目录")
            if (failed > 0) append("（$failed 张未能恢复，可稍后重试）")
        }
        return SyncActionResult(restored, failed, targetBatchId, msg)
    }

    private suspend fun undoLegacyFileMove(
        targetBatchId: String,
        records: List<SyncHistoryEntity>,
        photoDao: com.photoorganizer.app.data.db.PhotoDao,
        historyDao: com.photoorganizer.app.data.db.SyncHistoryDao
    ): SyncActionResult {
        val pathsToScan = mutableListOf<String>()
        val revertedRecordIds = mutableListOf<Long>()
        var restored = 0
        var failed = 0

        for (rec in records) {
            val currentFile = File(rec.syncedPath)
            if (!currentFile.exists()) {
                failed++
                continue
            }
            val origFile = File(rec.originalPath)
            origFile.parentFile?.mkdirs()
            val targetDest = if (origFile.exists()) {
                resolveNonCollidingFile(origFile.parentFile!!, origFile.name)
            } else {
                origFile
            }

            if (moveFileSafely(currentFile, targetDest)) {
                val restoredFolder = targetDest.parentFile?.absolutePath
                    ?.substringAfter("/storage/emulated/0/", missingDelimiterValue = targetDest.parent.orEmpty())
                    .orEmpty()
                val newModSec = (targetDest.lastModified() / 1000L).takeIf { it > 0L } ?: 0L
                photoDao.updateSyncLocation(
                    mediaId = rec.mediaId,
                    status = SyncStatus.UNSYNCED,
                    newPath = targetDest.absolutePath,
                    syncedPath = null,
                    newFolder = restoredFolder,
                    newFileName = targetDest.name,
                    originalRelativePath = null,
                    dateModifiedSec = newModSec,
                    lastAnalyzedModifiedSec = newModSec
                )
                pathsToScan.add(rec.syncedPath)
                pathsToScan.add(targetDest.absolutePath)
                revertedRecordIds.add(rec.id)
                restored++
            } else {
                failed++
            }
        }

        if (revertedRecordIds.isNotEmpty()) {
            historyDao.markRecordsReverted(revertedRecordIds)
        }
        refreshMediaScanner(pathsToScan)

        val msg = buildString {
            append("已撤销同步，恢复 $restored 张照片回原目录")
            if (failed > 0) append("（$failed 张未能恢复，可稍后重试）")
        }
        return SyncActionResult(restored, failed, targetBatchId, msg)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun createBatchWriteRequest(uris: List<Uri>): PendingIntent =
        MediaStore.createWriteRequest(context.contentResolver, uris)

    /**
     * Android 11+ safe system Trash preparation.
     * Collects all existing MediaStore URIs and creates ONE unified MediaStore.createTrashRequest
     * (30-day recoverable trash). Never calls File.delete().
     */
    @RequiresApi(Build.VERSION_CODES.R)
    suspend fun prepareTrashRequest(photos: List<PhotoEntity>): TrashPreparationResult = withContext(Dispatchers.IO) {
        if (photos.isEmpty()) {
            return@withContext TrashPreparationResult(null, emptyList(), 0, "未选择要清理的照片")
        }

        val existingUris = mutableListOf<Uri>()
        val existingIds = mutableListOf<Long>()
        val alreadyMissingIds = mutableListOf<Long>()

        for (photo in photos) {
            val row = queryMediaStoreRow(photo.mediaId)
            if (row != null) {
                existingUris.add(row.contentUri)
                existingIds.add(photo.mediaId)
            } else if (!File(photo.filePath).exists()) {
                alreadyMissingIds.add(photo.mediaId)
            }
        }

        if (alreadyMissingIds.isNotEmpty()) {
            database.photoDao().deleteByIds(alreadyMissingIds)
        }

        if (existingUris.isEmpty()) {
            val msg = if (alreadyMissingIds.isNotEmpty()) {
                "已清理 ${alreadyMissingIds.size} 条失效照片记录"
            } else {
                "选中的照片不存在或已在回收站中"
            }
            return@withContext TrashPreparationResult(null, emptyList(), alreadyMissingIds.size, msg)
        }

        val pendingIntent = runCatching {
            MediaStore.createTrashRequest(context.contentResolver, existingUris, true)
        }.getOrElse { ex ->
            Log.e(tag, "createTrashRequest failed for ${existingUris.size} URIs", ex)
            return@withContext TrashPreparationResult(
                pendingIntent = null,
                requestedMediaIds = emptyList(),
                alreadyMissingCleanedCount = alreadyMissingIds.size,
                message = "无法发起系统回收站请求：${ex.localizedMessage ?: "请稍后重试"}"
            )
        }

        TrashPreparationResult(
            pendingIntent = pendingIntent,
            requestedMediaIds = existingIds,
            alreadyMissingCleanedCount = alreadyMissingIds.size
        )
    }

    /**
     * Called ONLY after the user approves the system MediaStore.createTrashRequest dialog (RESULT_OK).
     * Verifies trashed status in MediaStore and removes only confirmed-trashed rows from Room DB.
     */
    suspend fun completeTrashAfterConsent(
        requestedMediaIds: List<Long>,
        alreadyCleanedCount: Int = 0
    ): SyncActionResult = withContext(Dispatchers.IO) {
        val confirmedTrashedIds = mutableListOf<Long>()
        var remainingFailed = 0

        for (mediaId in requestedMediaIds) {
            // Once IS_TRASHED=1 is set by MediaStore, the default query excludes the row.
            val stillVisible = queryMediaStoreRow(mediaId) != null
            if (!stillVisible) {
                confirmedTrashedIds.add(mediaId)
            } else {
                remainingFailed++
            }
        }

        if (confirmedTrashedIds.isNotEmpty()) {
            database.photoDao().deleteByIds(confirmedTrashedIds)
        }

        val totalCleaned = confirmedTrashedIds.size + alreadyCleanedCount
        val msg = buildString {
            append("已将 $totalCleaned 张照片移入回收站（30 天可恢复）")
            if (remainingFailed > 0) append("（$remainingFailed 张未能移入）")
        }
        SyncActionResult(totalCleaned, remainingFailed, null, msg)
    }

    /**
     * Legacy fallback deletion ONLY for Android 8-10 (Build.VERSION.SDK_INT < Build.VERSION_CODES.R),
     * where MediaStore.createTrashRequest does not exist.
     */
    suspend fun deletePhotosLegacy(photos: List<PhotoEntity>): SyncActionResult = withContext(Dispatchers.IO) {
        if (photos.isEmpty()) {
            return@withContext SyncActionResult(0, 0, null, "未选择要清理的照片")
        }

        val deletedIds = mutableListOf<Long>()
        val pathsToScan = mutableListOf<String>()
        var failed = 0

        for (photo in photos) {
            var deleted = false
            val file = File(photo.filePath)
            if (file.exists()) {
                deleted = runCatching { file.delete() }.getOrDefault(false)
            }
            if (!deleted && photo.contentUri.isNotBlank()) {
                deleted = runCatching {
                    context.contentResolver.delete(Uri.parse(photo.contentUri), null, null) > 0
                }.getOrDefault(false)
            }
            if (deleted || !file.exists()) {
                deletedIds.add(photo.mediaId)
                pathsToScan.add(photo.filePath)
            } else {
                failed++
            }
        }

        if (deletedIds.isNotEmpty()) {
            database.photoDao().deleteByIds(deletedIds)
        }
        refreshMediaScanner(pathsToScan)

        val msg = buildString {
            append("已清理 ${deletedIds.size} 张照片")
            if (failed > 0) append("（$failed 张删除失败，请检查存储权限）")
        }
        SyncActionResult(deletedIds.size, failed, null, msg)
    }

    private fun queryMediaStoreRow(mediaId: Long): MediaStoreRow? {
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId)
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Images.Media.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.MediaColumns.IS_TRASHED)
        }
        return runCatching {
            context.contentResolver.query(uri, projection.toTypedArray(), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val trashedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                    if (trashedIdx >= 0 && cursor.getInt(trashedIdx) != 0) {
                        return@use null
                    }
                }
                val name = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)) ?: ""
                val data = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)) ?: ""
                val dateMod = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED))
                val rel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relIdx = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                    if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""
                } else {
                    SyncStateReconciler.deriveRelativePathFromFilePath(data).orEmpty()
                }
                MediaStoreRow(
                    mediaId = mediaId,
                    contentUri = uri,
                    displayName = name,
                    dataPath = data,
                    relativePath = rel,
                    dateModifiedSec = dateMod
                )
            }
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun resolveUniqueDisplayNameInRelativePath(
        targetRelativePath: String,
        desiredName: String,
        excludeMediaId: Long
    ): String {
        val normalizedRel = SyncStateReconciler.normalizeRelativePath(targetRelativePath)
        val existingNamesLower = mutableSetOf<String>()

        runCatching {
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media._ID} != ?"
            val args = arrayOf(normalizedRel, excludeMediaId.toString())
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                selection,
                args,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    while (cursor.moveToNext()) {
                        cursor.getString(nameIdx)?.lowercase()?.let { existingNamesLower.add(it) }
                    }
                }
            }
        }

        val destDir = File(Environment.getExternalStorageDirectory(), normalizedRel.trimEnd('/'))
        fun collides(name: String): Boolean =
            name.lowercase() in existingNamesLower || File(destDir, name).exists()

        if (!collides(desiredName)) return desiredName

        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 1
        var candidate = "${base}_$counter$ext"
        while (collides(candidate)) {
            counter++
            candidate = "${base}_$counter$ext"
        }
        return candidate
    }

    private fun moveFileSafely(src: File, dst: File): Boolean {
        if (src.absolutePath == dst.absolutePath) return true
        return runCatching {
            if (src.renameTo(dst)) return true
            src.inputStream().use { input ->
                dst.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            dst.setLastModified(src.lastModified())
            if (dst.exists() && dst.length() == src.length()) {
                src.delete()
                true
            } else {
                dst.delete()
                false
            }
        }.getOrDefault(false)
    }

    private fun resolveNonCollidingFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dotIdx = fileName.lastIndexOf('.')
        val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun refreshMediaScanner(paths: List<String>) {
        if (paths.isEmpty()) return
        runCatching {
            MediaScannerConnection.scanFile(context, paths.distinct().toTypedArray(), null, null)
        }
    }
}
