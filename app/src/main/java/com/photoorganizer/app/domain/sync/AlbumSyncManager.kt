package com.photoorganizer.app.domain.sync

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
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
    val message: String
)

/**
 * Handles safe 1-level album sync (Pictures/拾光分类/<一级大类名称>/),
 * one-click undo sync via sync_history, and safe duplicate deletion.
 */
class AlbumSyncManager(
    private val context: Context,
    private val database: AppDatabase
) {
    private val rootAlbumFolderName = "拾光分类"

    suspend fun syncToSystemAlbums(
        mainCategoryFilter: String? = null,
        confirmedOnly: Boolean = false
    ): SyncActionResult = withContext(Dispatchers.IO) {
        val photoDao = database.photoDao()
        val historyDao = database.syncHistoryDao()

        val targets = when {
            !mainCategoryFilter.isNullOrBlank() -> photoDao.getVirtualPhotosForCategory(mainCategoryFilter)
            confirmedOnly -> photoDao.getConfirmedVirtualPhotos()
            else -> photoDao.getVirtualPhotos()
        }

        if (targets.isEmpty()) {
            return@withContext SyncActionResult(0, 0, null, "当前照片均已同步至系统相册")
        }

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

            val safeCategoryName = sanitizeFolderName(photo.mainCategory)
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

            val newFolder = "Pictures/$rootAlbumFolderName/$safeCategoryName"
            photoDao.updateSyncLocation(
                mediaId = photo.mediaId,
                status = SyncStatus.SYNCED,
                newPath = destFile.absolutePath,
                syncedPath = destFile.absolutePath,
                newFolder = newFolder
            )

            historyRecords.add(
                SyncHistoryEntity(
                    batchId = batchId,
                    mediaId = photo.mediaId,
                    originalPath = photo.filePath,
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
            if (failedCount > 0) append("（$failedCount 张失败，请确认已开启所有文件访问权限）")
        }
        SyncActionResult(successCount, failedCount, if (successCount > 0) batchId else null, msg)
    }

    suspend fun undoSyncBatch(batchId: String? = null): SyncActionResult = withContext(Dispatchers.IO) {
        val photoDao = database.photoDao()
        val historyDao = database.syncHistoryDao()

        val targetBatchId = batchId ?: historyDao.getLatestActiveBatchId()
            ?: return@withContext SyncActionResult(0, 0, null, "暂无可撤销的同步记录")

        val records = historyDao.getActiveByBatch(targetBatchId)
        if (records.isEmpty()) {
            return@withContext SyncActionResult(0, 0, targetBatchId, "该批次已经撤销过")
        }

        val pathsToScan = mutableListOf<String>()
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
                photoDao.updateSyncLocation(
                    mediaId = rec.mediaId,
                    status = SyncStatus.VIRTUAL,
                    newPath = targetDest.absolutePath,
                    syncedPath = null,
                    newFolder = restoredFolder
                )
                pathsToScan.add(rec.syncedPath)
                pathsToScan.add(targetDest.absolutePath)
                restored++
            } else {
                failed++
            }
        }

        if (restored > 0) {
            historyDao.markBatchReverted(targetBatchId)
        }
        refreshMediaScanner(pathsToScan)

        val msg = buildString {
            append("已撤销同步，恢复 $restored 张照片回原目录")
            if (failed > 0) append("（$failed 张未能恢复）")
        }
        SyncActionResult(restored, failed, targetBatchId, msg)
    }

    suspend fun deletePhotos(photos: List<PhotoEntity>): SyncActionResult = withContext(Dispatchers.IO) {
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
            // If file already disappeared on disk, clean up DB record as well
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
            append("已安全清理 ${deletedIds.size} 张照片")
            if (failed > 0) append("（$failed 张删除失败，请检查所有文件访问权限）")
        }
        SyncActionResult(deletedIds.size, failed, null, msg)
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

    private fun sanitizeFolderName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "未分类" }

    private fun refreshMediaScanner(paths: List<String>) {
        if (paths.isEmpty()) return
        runCatching {
            MediaScannerConnection.scanFile(context, paths.distinct().toTypedArray(), null, null)
        }
    }
}
