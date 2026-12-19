package com.photoorganizer.app.domain.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.photoorganizer.app.data.db.AppDatabase
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.data.prefs.AppSettingsRepository
import com.photoorganizer.app.domain.classifier.CjkTokenizer
import com.photoorganizer.app.domain.classifier.ClassificationInput
import com.photoorganizer.app.domain.classifier.ClassificationSource
import com.photoorganizer.app.domain.classifier.HybridClassifier
import com.photoorganizer.app.domain.classifier.RuleClassifier
import com.photoorganizer.app.domain.cloud.CloudVisionClient
import com.photoorganizer.app.domain.cloud.ContactSheetBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ScanProgress(
    val isScanning: Boolean = false,
    val phase: String = "",
    val processed: Int = 0,
    val total: Int = 0,
    val currentFileName: String = "",
    val newlyIndexed: Int = 0,
    val skippedUnchanged: Int = 0,
    val lastSummary: String = ""
) {
    val fraction: Float
        get() = if (total > 0) (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

private data class MediaStorePhoto(
    val mediaId: Long,
    val filePath: String,
    val contentUri: String,
    val fileName: String,
    val folderPath: String,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val dateTakenMs: Long,
    val mimeType: String
)

class PhotoScanManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: AppSettingsRepository,
    private val analyzer: OnDeviceAnalyzer,
    private val cloudClient: CloudVisionClient
) {
    private val scanMutex = Mutex()
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    suspend fun scanPhotos(forceReanalyze: Boolean = false): ScanProgress = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            database.ensureDefaultCategoriesSeeded()
            val settings = settingsRepository.getSettingsOnce()
            val activeRules = database.categoryDao().getAllOnce().map { it.toRule() }
            val photoDao = database.photoDao()

            _progress.value = ScanProgress(
                isScanning = true,
                phase = "正在检索相册目录...",
                processed = 0,
                total = 0
            )

            val discovered = queryMediaStorePhotos(settings)
            val existingById = photoDao.getAllIndexedStamps().associateBy { it.mediaId }

            val toProcess = if (forceReanalyze) {
                discovered
            } else {
                discovered.filter { item ->
                    val existing = existingById[item.mediaId]
                    existing == null || existing.lastAnalyzedModifiedSec != item.dateModifiedSec
                }
            }
            val skipped = discovered.size - toProcess.size

            // Prune deleted files from Room index
            val discoveredIds = discovered.map { it.mediaId }.toSet()
            val staleIds = existingById.keys.filter { it !in discoveredIds }
            if (staleIds.isNotEmpty()) {
                staleIds.chunked(200).forEach { chunk -> photoDao.deleteByIds(chunk) }
            }

            if (toProcess.isEmpty()) {
                val summary = "扫描完成：共 ${discovered.size} 张，无新增变更（跳过 $skipped 张）"
                val done = ScanProgress(
                    isScanning = false,
                    phase = "完成",
                    processed = discovered.size,
                    total = discovered.size,
                    newlyIndexed = 0,
                    skippedUnchanged = skipped,
                    lastSummary = summary
                )
                _progress.value = done
                return@withContext done
            }

            var processedCount = 0
            var newlyIndexed = 0

            for (item in toProcess) {
                processedCount++
                _progress.value = ScanProgress(
                    isScanning = true,
                    phase = "端侧 OCR 与视觉分类 ($processedCount/${toProcess.size})",
                    processed = processedCount,
                    total = toProcess.size,
                    currentFileName = item.fileName,
                    newlyIndexed = newlyIndexed,
                    skippedUnchanged = skipped
                )

                val existingEntity = photoDao.getById(item.mediaId)
                val localAnalysis = analyzer.analyze(item.filePath, item.contentUri)

                val classification = HybridClassifier.classify(
                    input = ClassificationInput(
                        fileName = item.fileName,
                        filePath = item.filePath,
                        ocrText = localAnalysis.ocrText,
                        imageLabels = localAnalysis.imageLabels,
                        hasCameraExif = localAnalysis.hasCameraExif
                    ),
                    rules = activeRules,
                    privacyShieldEnabled = settings.privacyShieldEnabled
                )

                // Preserve manual categorization if the user already reassigned this photo
                val keepManual = existingEntity?.classificationSource == ClassificationSource.MANUAL.code
                val finalMain = if (keepManual) existingEntity!!.mainCategory else classification.mainCategory
                val finalSub = if (keepManual) existingEntity!!.subCategory else classification.subCategory
                val finalConf = if (keepManual) 1.0f else classification.confidence
                val finalSource = if (keepManual) ClassificationSource.MANUAL.code else classification.source.code
                val finalReason = if (keepManual) existingEntity!!.classificationReason else classification.reason

                val isSyncedFolder = item.filePath.replace('\\', '/').contains("/Pictures/拾光分类/", ignoreCase = true)
                val syncStatus = when {
                    existingEntity?.syncStatus == SyncStatus.SYNCED -> SyncStatus.SYNCED
                    isSyncedFolder -> SyncStatus.SYNCED
                    else -> SyncStatus.VIRTUAL
                }

                val searchTokens = CjkTokenizer.buildSearchTokens(
                    item.fileName,
                    classification.sourceAppLabel,
                    finalMain,
                    finalSub,
                    localAnalysis.ocrText,
                    localAnalysis.imageLabels.joinToString(" ")
                )

                val entity = PhotoEntity(
                    mediaId = item.mediaId,
                    filePath = item.filePath,
                    contentUri = item.contentUri,
                    fileName = item.fileName,
                    folderPath = item.folderPath,
                    fileSize = item.fileSize,
                    width = item.width,
                    height = item.height,
                    dateAddedSec = item.dateAddedSec,
                    dateModifiedSec = item.dateModifiedSec,
                    dateTakenMs = item.dateTakenMs,
                    mimeType = item.mimeType,
                    sourceAppPkg = classification.sourceAppPkg,
                    sourceAppLabel = classification.sourceAppLabel,
                    mainCategory = finalMain,
                    subCategory = finalSub,
                    confidence = finalConf,
                    classificationSource = finalSource,
                    classificationReason = finalReason,
                    ocrText = localAnalysis.ocrText,
                    ocrSearchTokens = searchTokens,
                    imageLabels = localAnalysis.imageLabels.joinToString(", "),
                    isPrivateLocalOnly = existingEntity?.isPrivateLocalOnly ?: classification.isPrivateLocalOnly,
                    privacyReason = existingEntity?.privacyReason ?: classification.privacyReason,
                    md5Hash = localAnalysis.md5Hash,
                    dHash = localAnalysis.dHash,
                    syncStatus = syncStatus,
                    syncedPath = existingEntity?.syncedPath ?: if (isSyncedFolder) item.filePath else null,
                    lastAnalyzedModifiedSec = item.dateModifiedSec
                )
                photoDao.upsert(entity)
                newlyIndexed++
            }

            val summary = "扫描完成：新增/更新 $newlyIndexed 张，跳过未变更 $skipped 张"
            val done = ScanProgress(
                isScanning = false,
                phase = "完成",
                processed = toProcess.size,
                total = toProcess.size,
                newlyIndexed = newlyIndexed,
                skippedUnchanged = skipped,
                lastSummary = summary
            )
            _progress.value = done
            done
        }
    }

    /**
     * Re-runs Layer-1 + Layer-2 hybrid classification purely from stored OCR/labels/metadata
     * whenever the user edits category definitions or keywords in Settings (no ML Kit re-run needed).
     */
    suspend fun reclassifyAllLocally(): Int = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            database.ensureDefaultCategoriesSeeded()
            val settings = settingsRepository.getSettingsOnce()
            val activeRules = database.categoryDao().getAllOnce().map { it.toRule() }
            val photoDao = database.photoDao()
            val allPhotos = photoDao.getAllPhotosOnce()

            _progress.value = ScanProgress(
                isScanning = true,
                phase = "正在按最新关键词本地重分类...",
                processed = 0,
                total = allPhotos.size
            )

            var updated = 0
            allPhotos.forEachIndexed { idx, photo ->
                if (photo.classificationSource == ClassificationSource.MANUAL.code) return@forEachIndexed

                val labels = photo.imageLabels.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val result = HybridClassifier.classify(
                    input = ClassificationInput(
                        fileName = photo.fileName,
                        filePath = photo.filePath,
                        ocrText = photo.ocrText,
                        imageLabels = labels,
                        hasCameraExif = photo.folderPath.contains("DCIM/Camera", ignoreCase = true)
                    ),
                    rules = activeRules,
                    privacyShieldEnabled = settings.privacyShieldEnabled
                )

                val searchTokens = CjkTokenizer.buildSearchTokens(
                    photo.fileName,
                    result.sourceAppLabel,
                    result.mainCategory,
                    result.subCategory,
                    photo.ocrText,
                    photo.imageLabels
                )

                photoDao.update(
                    photo.copy(
                        mainCategory = result.mainCategory,
                        subCategory = result.subCategory,
                        confidence = result.confidence,
                        classificationSource = result.source.code,
                        classificationReason = result.reason,
                        sourceAppPkg = result.sourceAppPkg,
                        sourceAppLabel = result.sourceAppLabel,
                        isPrivateLocalOnly = result.isPrivateLocalOnly,
                        privacyReason = result.privacyReason,
                        ocrSearchTokens = searchTokens
                    )
                )
                updated++

                if ((idx + 1) % 20 == 0 || idx + 1 == allPhotos.size) {
                    _progress.value = ScanProgress(
                        isScanning = true,
                        phase = "本地重分类 (${idx + 1}/${allPhotos.size})",
                        processed = idx + 1,
                        total = allPhotos.size
                    )
                }
            }

            _progress.value = ScanProgress(
                isScanning = false,
                phase = "完成",
                processed = allPhotos.size,
                total = allPhotos.size,
                lastSummary = "已按最新规则重分类 $updated 张照片（保留手动分类项）"
            )
            updated
        }
    }

    /**
     * Runs optional Layer-3 cloud 4x4 contact-sheet classification on low-confidence non-private photos.
     */
    suspend fun runCloudFallback(): String = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            val settings = settingsRepository.getSettingsOnce()
            val config = settings.cloudConfig
            if (!config.isReady) {
                return@withContext "请先开启云端拼图兜底并填写有效的 API Key"
            }

            val activeRules = database.categoryDao().getAllOnce().map { it.toRule() }
            val photoDao = database.photoDao()
            val candidates = photoDao.getCloudFallbackCandidates(
                threshold = config.confidenceThreshold,
                limit = 64
            )
            if (candidates.isEmpty()) {
                return@withContext "当前没有需要云端兜底的低置信度非隐私照片"
            }

            val batches = candidates.chunked(ContactSheetBuilder.MAX_BATCH_SIZE)
            var totalUpdated = 0
            var totalSkippedPrivate = 0
            var lastError: String? = null

            batches.forEachIndexed { batchIdx, batch ->
                _progress.value = ScanProgress(
                    isScanning = true,
                    phase = "云端 4x4 拼图兜底 (${batchIdx + 1}/${batches.size} 批)",
                    processed = batchIdx,
                    total = batches.size
                )

                val outcome = cloudClient.classifyBatch(context, config, batch, activeRules)
                totalSkippedPrivate += outcome.skippedPrivateCount
                if (outcome.errorMessage != null) {
                    lastError = outcome.errorMessage
                } else {
                    for ((mediaId, slotResult) in outcome.updatedByMediaId) {
                        val photo = photoDao.getById(mediaId) ?: continue
                        val searchTokens = CjkTokenizer.buildSearchTokens(
                            photo.fileName,
                            photo.sourceAppLabel,
                            slotResult.mainCategory,
                            slotResult.subCategory,
                            photo.ocrText,
                            photo.imageLabels
                        )
                        photoDao.update(
                            photo.copy(
                                mainCategory = slotResult.mainCategory,
                                subCategory = slotResult.subCategory,
                                confidence = slotResult.confidence,
                                classificationSource = ClassificationSource.CLOUD_SHEET.code,
                                classificationReason = "云端4x4拼图: ${slotResult.summary.ifBlank { slotResult.subCategory }}",
                                ocrSearchTokens = searchTokens
                            )
                        )
                        totalUpdated++
                    }
                }
            }

            val summary = if (lastError != null && totalUpdated == 0) {
                "云端分类失败：$lastError"
            } else {
                buildString {
                    append("云端 4x4 拼图完成：已精修 $totalUpdated 张")
                    if (totalSkippedPrivate > 0) append("，隐私盾已拦截 $totalSkippedPrivate 张")
                    if (lastError != null) append("（部分批次异常：$lastError）")
                }
            }

            _progress.value = ScanProgress(
                isScanning = false,
                phase = "完成",
                processed = batches.size,
                total = batches.size,
                lastSummary = summary
            )
            summary
        }
    }

    private fun queryMediaStorePhotos(settings: AppSettings): List<MediaStorePhoto> {
        val activeRoots = settings.activeScanRoots().map { it.lowercase() }
        if (activeRoots.isEmpty()) return emptyList()

        val results = mutableListOf<MediaStorePhoto>()
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Images.Media.RELATIVE_PATH)
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection.toTypedArray(),
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dataIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val addedIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val modIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val takenIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idIdx)
                val fileName = cursor.getString(nameIdx) ?: continue
                val filePath = cursor.getString(dataIdx) ?: continue
                val fileSize = cursor.getLong(sizeIdx)
                if (fileSize <= 0L) continue

                if (settings.skipHiddenAndCache && RuleClassifier.shouldSkipPath(filePath)) {
                    continue
                }

                val relPath = if (relIdx >= 0) cursor.getString(relIdx)?.trim('/') else null
                val folderPath = relPath ?: File(filePath).parent.orEmpty()

                if (!matchesScanRoots(filePath, folderPath, activeRoots)) {
                    continue
                }

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaId
                ).toString()

                val dateAdded = cursor.getLong(addedIdx)
                val dateMod = cursor.getLong(modIdx)
                val dateTaken = cursor.getLong(takenIdx).takeIf { it > 0L } ?: (dateAdded * 1000L)

                results.add(
                    MediaStorePhoto(
                        mediaId = mediaId,
                        filePath = filePath,
                        contentUri = contentUri,
                        fileName = fileName,
                        folderPath = folderPath,
                        fileSize = fileSize,
                        width = cursor.getInt(widthIdx),
                        height = cursor.getInt(heightIdx),
                        dateAddedSec = dateAdded,
                        dateModifiedSec = dateMod,
                        dateTakenMs = dateTaken,
                        mimeType = cursor.getString(mimeIdx) ?: "image/jpeg"
                    )
                )
            }
        }
        return results
    }

    private fun matchesScanRoots(filePath: String, folderPath: String, activeRootsLower: List<String>): Boolean {
        val normFile = filePath.replace('\\', '/').lowercase()
        val normFolder = folderPath.replace('\\', '/').trim('/').lowercase()
        return activeRootsLower.any { root ->
            normFolder == root ||
                normFolder.startsWith("$root/") ||
                normFile.contains("/$root/")
        }
    }
}
