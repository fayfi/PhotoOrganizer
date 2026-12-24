package com.photoorganizer.app.domain.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.photoorganizer.app.data.db.AppDatabase
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.ReviewStatus
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.data.prefs.AppSettingsRepository
import com.photoorganizer.app.domain.classifier.CategoryTaxonomyHelper
import com.photoorganizer.app.domain.classifier.CjkTokenizer
import com.photoorganizer.app.domain.classifier.ClassificationInput
import com.photoorganizer.app.domain.classifier.ClassificationSource
import com.photoorganizer.app.domain.classifier.HybridClassifier
import com.photoorganizer.app.domain.classifier.RuleClassifier
import com.photoorganizer.app.domain.cloud.CloudClusterOutcome
import com.photoorganizer.app.domain.cloud.CloudClusterProposal
import com.photoorganizer.app.domain.cloud.CloudStrategyMode
import com.photoorganizer.app.domain.cloud.CloudVisionClient
import com.photoorganizer.app.domain.cloud.ContactSheetBuilder
import com.photoorganizer.app.domain.sync.SyncStateReconciler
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
            val activeRules = CategoryTaxonomyHelper.filterActiveRules(
                database.categoryDao().getAllOnce().map { it.toRule() }
            )
            val photoDao = database.photoDao()

            _progress.value = ScanProgress(
                isScanning = true,
                phase = "正在扫描相册照片...",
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
            val movedOnly = if (forceReanalyze) {
                emptyList()
            } else {
                discovered.filter { item ->
                    val existing = existingById[item.mediaId]
                    existing != null &&
                        existing.lastAnalyzedModifiedSec == item.dateModifiedSec &&
                        SyncStateReconciler.hasLocationChanged(
                            existingFilePath = existing.filePath,
                            existingFolderPath = existing.folderPath,
                            newFilePath = item.filePath,
                            newFolderPath = item.folderPath
                        )
                }
            }
            val skipped = discovered.size - toProcess.size - movedOnly.size

            // Prune deleted files from Room index
            val discoveredIds = discovered.map { it.mediaId }.toSet()
            val staleIds = existingById.keys.filter { it !in discoveredIds }
            if (staleIds.isNotEmpty()) {
                staleIds.chunked(200).forEach { chunk -> photoDao.deleteByIds(chunk) }
            }

            // Reconcile photos moved externally (e.g. in System Gallery) without mtime change
            var relocatedCount = 0
            for (item in movedOnly) {
                val existingEntity = photoDao.getById(item.mediaId) ?: continue
                val reconciled = SyncStateReconciler.reconcileScannedLocation(
                    existingOriginalRelativePath = existingEntity.originalRelativePath,
                    filePath = item.filePath,
                    folderPath = item.folderPath,
                    finalMainCategory = existingEntity.mainCategory
                )
                photoDao.updateExternalLocation(
                    mediaId = item.mediaId,
                    newPath = item.filePath,
                    contentUri = item.contentUri,
                    fileName = item.fileName,
                    newFolder = item.folderPath,
                    syncStatus = reconciled.syncStatus,
                    syncedPath = reconciled.syncedPath,
                    originalRelativePath = reconciled.originalRelativePath
                )
                relocatedCount++
            }

            if (toProcess.isEmpty()) {
                val summary = if (relocatedCount > 0) {
                    "扫描完成：共 ${discovered.size} 张，路径同步更新 $relocatedCount 张（跳过 $skipped 张）"
                } else {
                    "扫描完成：共 ${discovered.size} 张，无新增变更（跳过 $skipped 张）"
                }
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
            val newlySavedPhotos = mutableListOf<PhotoEntity>()

            for (item in toProcess) {
                processedCount++
                _progress.value = ScanProgress(
                    isScanning = true,
                    phase = "正在识别照片 ($processedCount/${toProcess.size})",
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
                val finalSub = if (keepManual) existingEntity!!.subCategory else classification.dynamicSubTag
                val finalConf = if (keepManual) 1.0f else classification.confidence
                val finalSource = if (keepManual) ClassificationSource.MANUAL.code else classification.source.code
                val finalReason = if (keepManual) existingEntity!!.classificationReason else classification.reason

                val reviewStatus = when {
                    keepManual -> ReviewStatus.CONFIRMED
                    existingEntity?.reviewStatus == ReviewStatus.CONFIRMED && !forceReanalyze -> ReviewStatus.CONFIRMED
                    else -> ReviewStatus.PENDING
                }

                val reconciledLocation = SyncStateReconciler.reconcileScannedLocation(
                    existingOriginalRelativePath = existingEntity?.originalRelativePath,
                    filePath = item.filePath,
                    folderPath = item.folderPath,
                    finalMainCategory = finalMain
                )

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
                    syncStatus = reconciledLocation.syncStatus,
                    syncedPath = reconciledLocation.syncedPath,
                    originalRelativePath = reconciledLocation.originalRelativePath,
                    lastAnalyzedModifiedSec = item.dateModifiedSec,
                    reviewStatus = reviewStatus
                )
                photoDao.upsert(entity)
                newlySavedPhotos.add(entity)
                newlyIndexed++
            }

            // Optional automatic Cloud 4x4 refinement based on user's selected CloudStrategyMode
            var cloudRefined = 0
            val cloudConfig = settings.cloudConfig
            if (cloudConfig.isReady && newlySavedPhotos.isNotEmpty()) {
                val cloudTargets = when (cloudConfig.strategyMode) {
                    CloudStrategyMode.OFFLINE_ONLY -> emptyList()
                    CloudStrategyMode.CONTACT_SHEET_FALLBACK -> newlySavedPhotos.filter {
                        !it.isPrivateLocalOnly &&
                            it.classificationSource != ClassificationSource.MANUAL.code &&
                            it.confidence < cloudConfig.confidenceThreshold
                    }.take(32)
                    CloudStrategyMode.FULL_AI_AUTO_CLUSTER -> newlySavedPhotos.filter {
                        !it.isPrivateLocalOnly &&
                            it.classificationSource != ClassificationSource.MANUAL.code
                    }.take(64)
                }

                if (cloudTargets.isNotEmpty()) {
                    val batches = cloudTargets.chunked(ContactSheetBuilder.MAX_BATCH_SIZE)
                    batches.forEachIndexed { idx, batch ->
                        _progress.value = ScanProgress(
                            isScanning = true,
                            phase = "正在批量精修 (${idx + 1}/${batches.size} 批)",
                            processed = idx,
                            total = batches.size
                        )
                        val outcome = cloudClient.classifyBatch(context, cloudConfig, batch, activeRules)
                        if (outcome.errorMessage == null) {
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
                                val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                                    currentSyncStatus = photo.syncStatus,
                                    syncedPath = photo.syncedPath,
                                    newMainCategory = slotResult.mainCategory
                                )
                                photoDao.update(
                                    photo.copy(
                                        mainCategory = slotResult.mainCategory,
                                        subCategory = slotResult.subCategory,
                                        confidence = slotResult.confidence,
                                        classificationSource = ClassificationSource.CLOUD_SHEET.code,
                                        classificationReason = "云端识别：${slotResult.summary.ifBlank { slotResult.subCategory }}",
                                        ocrSearchTokens = searchTokens,
                                        syncStatus = nextSyncStatus
                                    )
                                )
                                cloudRefined++
                            }
                        }
                    }
                }
            }

            val summary = buildString {
                append("扫描完成：新增/更新 $newlyIndexed 张")
                if (cloudRefined > 0) append("，云端精修 $cloudRefined 张")
                if (skipped > 0) append("，跳过未变更 $skipped 张")
            }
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
     * whenever the user edits category definitions, creates a custom category, or switches preset packs.
     */
    suspend fun reclassifyAllLocally(): Int = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            database.ensureDefaultCategoriesSeeded()
            val settings = settingsRepository.getSettingsOnce()
            val activeRules = CategoryTaxonomyHelper.filterActiveRules(
                database.categoryDao().getAllOnce().map { it.toRule() }
            )
            val photoDao = database.photoDao()
            val allPhotos = photoDao.getAllPhotosOnce()

            _progress.value = ScanProgress(
                isScanning = true,
                phase = "正在按最新分类规则本地重匹配...",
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
                    result.dynamicSubTag,
                    photo.ocrText,
                    photo.imageLabels
                )

                val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                    currentSyncStatus = photo.syncStatus,
                    syncedPath = photo.syncedPath,
                    newMainCategory = result.mainCategory
                )
                photoDao.update(
                    photo.copy(
                        mainCategory = result.mainCategory,
                        subCategory = result.dynamicSubTag,
                        confidence = result.confidence,
                        classificationSource = result.source.code,
                        classificationReason = result.reason,
                        sourceAppPkg = result.sourceAppPkg,
                        sourceAppLabel = result.sourceAppLabel,
                        isPrivateLocalOnly = result.isPrivateLocalOnly,
                        privacyReason = result.privacyReason,
                        ocrSearchTokens = searchTokens,
                        syncStatus = nextSyncStatus
                    )
                )
                updated++

                if ((idx + 1) % 20 == 0 || idx + 1 == allPhotos.size) {
                    _progress.value = ScanProgress(
                        isScanning = true,
                        phase = "本地重匹配 (${idx + 1}/${allPhotos.size})",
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
                lastSummary = "已按最新规则重匹配 $updated 张照片（保留手动归档项）"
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
            if (!config.isConfigured) {
                return@withContext "请先在智能识别中填写有效的 API Key"
            }

            val activeRules = CategoryTaxonomyHelper.filterActiveRules(
                database.categoryDao().getAllOnce().map { it.toRule() }
            )
            val photoDao = database.photoDao()
            val candidates = photoDao.getCloudFallbackCandidates(
                threshold = config.confidenceThreshold,
                limit = 64
            )
            if (candidates.isEmpty()) {
                return@withContext "当前没有需要云端精修的照片"
            }

            val batches = candidates.chunked(ContactSheetBuilder.MAX_BATCH_SIZE)
            var totalUpdated = 0
            var totalSkippedPrivate = 0
            var lastError: String? = null

            batches.forEachIndexed { batchIdx, batch ->
                _progress.value = ScanProgress(
                    isScanning = true,
                    phase = "正在批量精修 (${batchIdx + 1}/${batches.size} 批)",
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
                        val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                            currentSyncStatus = photo.syncStatus,
                            syncedPath = photo.syncedPath,
                            newMainCategory = slotResult.mainCategory
                        )
                        photoDao.update(
                            photo.copy(
                                mainCategory = slotResult.mainCategory,
                                subCategory = slotResult.subCategory,
                                confidence = slotResult.confidence,
                                classificationSource = ClassificationSource.CLOUD_SHEET.code,
                                classificationReason = "云端4x4拼图: ${slotResult.summary.ifBlank { slotResult.subCategory }}",
                                ocrSearchTokens = searchTokens,
                                syncStatus = nextSyncStatus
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
                    append("批量精修完成：已更新 $totalUpdated 张")
                    if (totalSkippedPrivate > 0) append("，已跳过 $totalSkippedPrivate 张敏感照片")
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

    /**
     * Packs up to 16 pending/low-confidence non-private photos into a 4x4 contact sheet and
     * asks the cloud vision LLM to propose 1-3 new Chinese categories.
     */
    suspend fun proposeNewCategoriesWithCloud(): CloudClusterOutcome = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            val settings = settingsRepository.getSettingsOnce()
            val config = settings.cloudConfig
            if (!config.isConfigured) {
                return@withContext CloudClusterOutcome(emptyList(), 0, 0, "请先在智能识别中配置 API Key")
            }

            val photoDao = database.photoDao()
            val existingMains = database.categoryDao().getAllOnce().map { it.mainCategory }.distinct()
            val candidates = photoDao.getAutoClusterCandidates(
                threshold = config.confidenceThreshold,
                limit = ContactSheetBuilder.MAX_BATCH_SIZE
            )
            if (candidates.isEmpty()) {
                return@withContext CloudClusterOutcome(emptyList(), 0, 0, "暂无可聚类的非隐私待整理照片")
            }

            _progress.value = ScanProgress(
                isScanning = true,
                phase = "正在分析 ${candidates.size} 张照片以发现新分类...",
                processed = 0,
                total = 1
            )

            val outcome = cloudClient.proposeNewCategories(
                context = context,
                config = config,
                photos = candidates,
                existingMainCategories = existingMains
            )

            _progress.value = ScanProgress(
                isScanning = false,
                phase = "完成",
                processed = 1,
                total = 1,
                lastSummary = outcome.errorMessage ?: "AI 提议了 ${outcome.proposals.size} 个新分类"
            )
            outcome
        }
    }

    /**
     * Accepts an AI auto-cluster proposal: creates the new category in Room and archives its matched photos.
     */
    suspend fun applyClusterProposal(proposal: CloudClusterProposal): Int = withContext(Dispatchers.IO) {
        val categoryDao = database.categoryDao()
        val photoDao = database.photoDao()
        val existing = categoryDao.getAllOnce()
        val nextMainOrder = (existing.maxOfOrNull { it.mainOrder } ?: 8) + 1
        val catName = proposal.categoryName.trim()
        if (catName.isEmpty()) return@withContext 0

        val existingMain = existing.firstOrNull { it.mainCategory == catName }
        if (existingMain == null) {
            categoryDao.upsert(
                CategoryDefinitionEntity(
                    id = "ai_cluster_${System.currentTimeMillis()}_${catName.hashCode()}",
                    mainCategory = catName,
                    subCategory = catName,
                    mainOrder = nextMainOrder,
                    subOrder = 1,
                    keywordsCsv = proposal.keywords.joinToString(", "),
                    description = proposal.description,
                    isUserCustom = true,
                    isEnabled = true
                )
            )
        }

        var movedCount = 0
        for (mediaId in proposal.mediaIds) {
            val photo = photoDao.getById(mediaId) ?: continue
            val tokens = CjkTokenizer.buildSearchTokens(
                photo.fileName,
                photo.sourceAppLabel,
                catName,
                catName,
                photo.ocrText,
                photo.imageLabels
            )
            val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                currentSyncStatus = photo.syncStatus,
                syncedPath = photo.syncedPath,
                newMainCategory = catName
            )
            photoDao.update(
                photo.copy(
                    mainCategory = catName,
                    subCategory = catName,
                    confidence = 0.92f,
                    classificationSource = ClassificationSource.CLOUD_SHEET.code,
                    classificationReason = "AI 聚类新建分类：${proposal.description.ifBlank { catName }}",
                    ocrSearchTokens = tokens,
                    reviewStatus = ReviewStatus.CONFIRMED,
                    syncStatus = nextSyncStatus
                )
            )
            movedCount++
        }
        movedCount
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.MediaColumns.IS_TRASHED)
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
            val trashedIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
            } else -1

            while (cursor.moveToNext()) {
                if (trashedIdx >= 0 && cursor.getInt(trashedIdx) != 0) continue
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
