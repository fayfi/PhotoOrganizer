package com.photoorganizer.app.domain.sync

import com.photoorganizer.app.data.db.SyncStatus

data class ReconciledLocation(
    val syncStatus: String,
    val syncedPath: String?,
    val originalRelativePath: String?
)

/**
 * Pure, deterministic dual-ledger sync reconciler shared by AlbumSyncManager,
 * PhotoScanManager, and MainViewModel.
 *
 * Sync lifecycle (3-state):
 * - UNSYNCED: photo is only virtually categorized in Room (not in Pictures/拾光分类/).
 * - SYNCED: photo physically resides in Pictures/拾光分类/<sanitized mainCategory>/.
 * - OUT_OF_SYNC: photo was previously synced, then its mainCategory changed in Room;
 *   syncedPath & originalRelativePath are preserved until re-synced or undone.
 */
object SyncStateReconciler {
    const val ROOT_ALBUM_FOLDER = "拾光分类"
    const val SYNCED_ROOT_RELATIVE_PREFIX = "Pictures/$ROOT_ALBUM_FOLDER/"

    fun sanitizeFolderName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "未分类" }

    fun targetRelativePathForCategory(mainCategory: String): String =
        "$SYNCED_ROOT_RELATIVE_PREFIX${sanitizeFolderName(mainCategory)}/"

    fun normalizeRelativePath(raw: String?): String {
        val cleaned = raw.orEmpty()
            .replace('\\', '/')
            .trim()
            .trim('/')
        return if (cleaned.isEmpty()) "" else "$cleaned/"
    }

    fun folderPathFromRelativePath(relativePath: String?): String =
        relativePath.orEmpty().replace('\\', '/').trim().trim('/')

    /**
     * Derives a MediaStore RELATIVE_PATH (with trailing slash) from an absolute storage path.
     * Example: "/storage/emulated/0/DCIM/Camera/IMG_1.jpg" -> "DCIM/Camera/"
     */
    fun deriveRelativePathFromFilePath(filePath: String?): String? {
        if (filePath.isNullOrBlank()) return null
        val norm = filePath.replace('\\', '/')
        val relativeFile = when {
            norm.startsWith("/storage/emulated/0/", ignoreCase = true) ->
                norm.substring("/storage/emulated/0/".length)
            norm.startsWith("/sdcard/", ignoreCase = true) ->
                norm.substring("/sdcard/".length)
            else -> {
                val idx = norm.indexOf("/Pictures/", ignoreCase = true)
                    .takeIf { it >= 0 }
                    ?: norm.indexOf("/DCIM/", ignoreCase = true).takeIf { it >= 0 }
                    ?: norm.indexOf("/Download/", ignoreCase = true).takeIf { it >= 0 }
                    ?: return null
                norm.substring(idx + 1)
            }
        }
        val lastSlash = relativeFile.lastIndexOf('/')
        if (lastSlash <= 0) return ""
        return normalizeRelativePath(relativeFile.substring(0, lastSlash))
    }

    fun isInsideSyncedRoot(filePath: String?, folderPath: String?): Boolean {
        val normFolder = folderPathFromRelativePath(folderPath)
        if (normFolder.equals("Pictures/$ROOT_ALBUM_FOLDER", ignoreCase = true) ||
            normFolder.startsWith(SYNCED_ROOT_RELATIVE_PREFIX, ignoreCase = true)
        ) {
            return true
        }
        val normFile = filePath.orEmpty().replace('\\', '/')
        return normFile.contains("/$SYNCED_ROOT_RELATIVE_PREFIX", ignoreCase = true)
    }

    /**
     * Extracts the immediate category folder name under Pictures/拾光分类/<folder>/, if any.
     */
    fun extractSyncedCategoryFolder(filePath: String?, folderPath: String?): String? {
        val normFolder = folderPathFromRelativePath(folderPath)
        if (normFolder.startsWith(SYNCED_ROOT_RELATIVE_PREFIX, ignoreCase = true)) {
            val remainder = normFolder.substring(SYNCED_ROOT_RELATIVE_PREFIX.length)
            return remainder.substringBefore('/').takeIf { it.isNotBlank() }
        }
        val normFile = filePath.orEmpty().replace('\\', '/')
        val marker = "/$SYNCED_ROOT_RELATIVE_PREFIX"
        val idx = normFile.indexOf(marker, ignoreCase = true)
        if (idx >= 0) {
            val remainder = normFile.substring(idx + marker.length)
            if (remainder.contains('/')) {
                return remainder.substringBefore('/').takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    /**
     * Reconciles syncStatus when a photo's mainCategory mutates in Room.
     * Preserves syncedPath & originalRelativePath (caller must NOT wipe them).
     */
    fun afterCategoryChange(
        currentSyncStatus: String,
        syncedPath: String?,
        newMainCategory: String
    ): String {
        if (currentSyncStatus == SyncStatus.UNSYNCED || currentSyncStatus == SyncStatus.VIRTUAL) {
            return SyncStatus.UNSYNCED
        }
        val expectedFolder = sanitizeFolderName(newMainCategory)
        val currentFolder = extractSyncedCategoryFolder(syncedPath, null)
        return if (currentFolder != null && currentFolder.equals(expectedFolder, ignoreCase = true)) {
            SyncStatus.SYNCED
        } else {
            SyncStatus.OUT_OF_SYNC
        }
    }

    /**
     * Reconciles syncStatus/syncedPath/originalRelativePath against the actual MediaStore location
     * observed during scanning (handles external gallery moves cleanly).
     */
    fun reconcileScannedLocation(
        existingOriginalRelativePath: String?,
        filePath: String,
        folderPath: String,
        finalMainCategory: String
    ): ReconciledLocation {
        if (isInsideSyncedRoot(filePath, folderPath)) {
            val folderCat = extractSyncedCategoryFolder(filePath, folderPath)
            val expectedCat = sanitizeFolderName(finalMainCategory)
            val status = if (folderCat != null && folderCat.equals(expectedCat, ignoreCase = true)) {
                SyncStatus.SYNCED
            } else {
                SyncStatus.OUT_OF_SYNC
            }
            return ReconciledLocation(
                syncStatus = status,
                syncedPath = filePath,
                originalRelativePath = existingOriginalRelativePath
            )
        }
        // Photo is outside Pictures/拾光分类/ -> either never synced or moved externally out of synced albums
        return ReconciledLocation(
            syncStatus = SyncStatus.UNSYNCED,
            syncedPath = null,
            originalRelativePath = null
        )
    }

    fun hasLocationChanged(
        existingFilePath: String,
        existingFolderPath: String,
        newFilePath: String,
        newFolderPath: String
    ): Boolean {
        val normOldFile = existingFilePath.replace('\\', '/')
        val normNewFile = newFilePath.replace('\\', '/')
        val normOldFolder = folderPathFromRelativePath(existingFolderPath)
        val normNewFolder = folderPathFromRelativePath(newFolderPath)
        return normOldFile != normNewFile || normOldFolder != normNewFolder
    }
}
