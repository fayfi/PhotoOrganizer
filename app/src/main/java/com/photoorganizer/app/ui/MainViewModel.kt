package com.photoorganizer.app.ui

import android.app.Application
import android.app.PendingIntent
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.photoorganizer.app.BuildConfig
import com.photoorganizer.app.PhotoOrganizerApp
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.ReviewStatus
import com.photoorganizer.app.data.db.SyncBatchSummary
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.domain.classifier.CategoryPresetPack
import com.photoorganizer.app.domain.classifier.CategoryTaxonomyHelper
import com.photoorganizer.app.domain.classifier.CjkTokenizer
import com.photoorganizer.app.domain.classifier.DynamicSubTagAggregator
import com.photoorganizer.app.domain.cloud.CloudClusterProposal
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.cloud.CloudConnectionTestResult
import com.photoorganizer.app.domain.cloud.CloudStrategyMode
import com.photoorganizer.app.domain.dedup.DuplicateGroup
import com.photoorganizer.app.domain.dedup.DuplicateRecomputeGate
import com.photoorganizer.app.domain.dedup.PhotoSimilarityItem
import com.photoorganizer.app.domain.dedup.SimilarityGrouper
import com.photoorganizer.app.domain.scanner.IncrementalScanWorker
import com.photoorganizer.app.domain.scanner.ScanProgress
import com.photoorganizer.app.domain.sync.SyncStateReconciler
import com.photoorganizer.app.domain.triage.AutoConfirmedBatch
import com.photoorganizer.app.domain.triage.ConfidenceRouter
import com.photoorganizer.app.domain.triage.TriageEngine
import com.photoorganizer.app.domain.update.ReleaseInfo
import com.photoorganizer.app.domain.update.UpdateCheckResult
import com.photoorganizer.app.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainCategoryCardModel(
    val mainCategory: String,
    val totalCount: Int,
    val pendingSyncCount: Int,
    val previewPhotos: List<PhotoEntity>,
    val isEnabled: Boolean = true
)

data class DuplicateSummaryState(
    val exactGroups: List<DuplicateGroup> = emptyList(),
    val similarGroups: List<DuplicateGroup> = emptyList()
) {
    val totalGroupCount: Int
        get() = exactGroups.size + similarGroups.size

    val reclaimableBytes: Long
        get() = exactGroups.sumOf { it.reclaimableBytes } + similarGroups.sumOf { it.reclaimableBytes }
}

sealed interface ConnectionTestUiState {
    data object Idle : ConnectionTestUiState
    data object Testing : ConnectionTestUiState
    data class Completed(val result: CloudConnectionTestResult) : ConnectionTestUiState
}

sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data class UpToDate(val latestTag: String) : UpdateCheckUiState
    data class UpdateAvailable(val currentVersion: String, val release: ReleaseInfo) : UpdateCheckUiState
    data class Error(val message: String) : UpdateCheckUiState
}

sealed interface PendingMediaConsentAction {
    data class SyncSystemAlbums(
        val mainCategoryFilter: String?,
        val confirmedOnly: Boolean
    ) : PendingMediaConsentAction

    data class UndoSyncBatch(
        val batchId: String?
    ) : PendingMediaConsentAction

    data class TrashPhotos(
        val mediaIds: List<Long>,
        val alreadyCleanedCount: Int
    ) : PendingMediaConsentAction
}

data class PendingMediaConsentRequest(
    val pendingIntent: PendingIntent,
    val action: PendingMediaConsentAction
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PhotoOrganizerApp
    private val db = app.database
    private val photoDao = db.photoDao()
    private val categoryDao = db.categoryDao()
    private val syncHistoryDao = db.syncHistoryDao()
    private val settingsRepo = app.settingsRepository

    val scanProgress: StateFlow<ScanProgress> = app.scanManager.progress

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    val categories: StateFlow<List<CategoryDefinitionEntity>> = categoryDao.observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val allPhotos: StateFlow<List<PhotoEntity>> = photoDao.observeAllPhotos().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val totalPhotoCount: StateFlow<Int> = photoDao.observeTotalCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    val pendingSyncCount: StateFlow<Int> = photoDao.observePendingSyncCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    val confirmedPendingSyncCount: StateFlow<Int> = photoDao.observeConfirmedPendingSyncCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    val confirmedOutOfSyncCount: StateFlow<Int> = photoDao.observeConfirmedOutOfSyncCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    val syncBatches: StateFlow<List<SyncBatchSummary>> = syncHistoryDao.observeBatches().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val cloudCandidateCount: StateFlow<Int> = settings
        .flatMapLatest { s -> photoDao.observeCloudCandidateCount(s.cloudConfig.confidenceThreshold) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    /** Pending Triage Inbox items awaiting one-tap confirm or reassign (lowest confidence first). */
    val pendingInboxPhotos: StateFlow<List<PhotoEntity>> = allPhotos
        .map { photos -> TriageEngine.pendingQueue(photos) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /** Count of PENDING items eligible for bulk-accept (confidence >= 0.60 and valid category). */
    val recommendedPendingCount: StateFlow<Int> = pendingInboxPhotos
        .map { pending -> pending.count(TriageEngine::isRecommendedForBulkAccept) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    /** Latest un-dismissed scan batch of AUTO_CONFIRMED photos for optional spot-check & revert. */
    val latestAutoConfirmedBatch: StateFlow<AutoConfirmedBatch?> = combine(
        allPhotos,
        settings
    ) { photos, currentSettings ->
        TriageEngine.latestAutoConfirmedBatch(
            photos = photos,
            dismissedBatchId = currentSettings.dismissedAutoBatchId
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    /** All categories with counts (including empty ones, for management screens). */
    val allMainCategoryCards: StateFlow<List<MainCategoryCardModel>> = combine(
        categories,
        allPhotos
    ) { defs, photos ->
        val grouped = photos.groupBy { it.mainCategory }
        val enabledByMain = defs.groupBy { it.mainCategory }.mapValues { entry ->
            entry.value.any { it.isEnabled }
        }
        val definedMains = defs
            .sortedBy { it.mainOrder }
            .map { it.mainCategory }
            .distinct()
        val extraMainsFromPhotos = grouped.keys.filter { it !in definedMains }
        val orderedMains = definedMains + extraMainsFromPhotos

        orderedMains.map { main ->
            val list = grouped[main].orEmpty()
            MainCategoryCardModel(
                mainCategory = main,
                totalCount = list.size,
                pendingSyncCount = list.count { SyncStatus.isPendingSync(it.syncStatus) },
                previewPhotos = list.take(4),
                isEnabled = enabledByMain[main] ?: true
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** Dynamic live non-empty albums shown on Homepage (0-photo categories auto-hidden). */
    val visibleAlbumCards: StateFlow<List<MainCategoryCardModel>> = allMainCategoryCards
        .map { all ->
            CategoryTaxonomyHelper.partitionByNonEmpty(
                items = all,
                nameOf = { it.mainCategory },
                countOf = { it.totalCount }
            ).visibleNonEmpty
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /** Empty categories automatically hidden from the homepage list. */
    val hiddenEmptyCategoryNames: StateFlow<List<String>> = allMainCategoryCards
        .map { all ->
            CategoryTaxonomyHelper.partitionByNonEmpty(
                items = all,
                nameOf = { it.mainCategory },
                countOf = { it.totalCount }
            ).hiddenEmptyNames
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _selectedMainCategory = MutableStateFlow<String?>(null)
    val selectedMainCategory: StateFlow<String?> = _selectedMainCategory.asStateFlow()

    private val _selectedSubCategory = MutableStateFlow<String?>(null)
    val selectedSubCategory: StateFlow<String?> = _selectedSubCategory.asStateFlow()

    val selectedCategoryPhotos: StateFlow<List<PhotoEntity>> = combine(
        _selectedMainCategory,
        _selectedSubCategory,
        allPhotos
    ) { main, sub, photos ->
        if (main == null) emptyList()
        else photos.filter { photo ->
            photo.mainCategory == main && (sub == null || photo.subCategory == sub)
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    // Search state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<PhotoEntity>> = _searchQuery
        .flatMapLatest { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                flowOf(emptyList())
            } else {
                val fts = CjkTokenizer.buildFtsQuery(trimmed)
                if (fts.isNotBlank()) {
                    photoDao.searchWithFts(fts, trimmed)
                } else {
                    photoDao.searchLikeOnly(trimmed)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    // Duplicate & similar grouping state — gated on !isScanning so O(N^2) clustering
    // never thrashes during active Room upsert loops; runs once after scan finishes.
    val duplicatesState: StateFlow<DuplicateSummaryState> = DuplicateRecomputeGate
        .gatedSnapshots(
            itemsFlow = allPhotos.map { photos ->
                photos.map {
                    PhotoSimilarityItem(
                        mediaId = it.mediaId,
                        filePath = it.filePath,
                        contentUri = it.contentUri,
                        fileName = it.fileName,
                        fileSize = it.fileSize,
                        width = it.width,
                        height = it.height,
                        dateTakenMs = it.dateTakenMs,
                        md5Hash = it.md5Hash,
                        dHash = it.dHash
                    )
                }
            },
            isScanningFlow = scanProgress.map { it.isScanning }
        )
        .mapLatest { items ->
            val exact = SimilarityGrouper.groupExactDuplicates(items)
            val exactDuplicateDeleteIds = exact.flatMap { it.defaultSelectedDeleteIds }.toSet()
            val similar = SimilarityGrouper.groupSimilarPhotos(
                items = items,
                maxHammingDistance = 8,
                excludeMediaIds = exactDuplicateDeleteIds
            )
            DuplicateSummaryState(exactGroups = exact, similarGroups = similar)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DuplicateSummaryState()
        )

    // AI Engine test connection state
    private val _connectionTestState = MutableStateFlow<ConnectionTestUiState>(ConnectionTestUiState.Idle)
    val connectionTestState: StateFlow<ConnectionTestUiState> = _connectionTestState.asStateFlow()

    // AI Auto-Clustering proposals state
    private val _aiClusterProposals = MutableStateFlow<List<CloudClusterProposal>>(emptyList())
    val aiClusterProposals: StateFlow<List<CloudClusterProposal>> = _aiClusterProposals.asStateFlow()

    private val _isClusteringProposals = MutableStateFlow(false)
    val isClusteringProposals: StateFlow<Boolean> = _isClusteringProposals.asStateFlow()

    // In-app GitHub update check state
    private val _updateCheckState = MutableStateFlow<UpdateCheckUiState>(UpdateCheckUiState.Idle)
    val updateCheckState: StateFlow<UpdateCheckUiState> = _updateCheckState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingMediaConsent = MutableStateFlow<PendingMediaConsentRequest?>(null)
    val pendingMediaConsent: StateFlow<PendingMediaConsentRequest?> = _pendingMediaConsent.asStateFlow()

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun selectMainCategory(mainCategory: String?) {
        _selectedMainCategory.value = mainCategory
        _selectedSubCategory.value = null
    }

    fun selectSubCategory(subCategory: String?) {
        _selectedSubCategory.value = subCategory
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    // --- Triage Inbox actions ---

    fun confirmPendingPhoto(mediaId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            photoDao.updateReviewStatus(mediaId, ReviewStatus.CONFIRMED)
        }
    }

    fun confirmRecommendedPendingPhotos() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = photoDao.confirmRecommendedPending(ConfidenceRouter.INBOX_RECOMMENDED_MIN_CONFIDENCE)
            if (count > 0) {
                _snackbarMessage.value = "已采纳 $count 张推荐归类照片"
            }
        }
    }

    fun revertAutoConfirmedBatch(batchId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = photoDao.revertAutoConfirmedBatch(batchId)
            settingsRepo.setDismissedAutoBatchId(null)
            if (count > 0) {
                _snackbarMessage.value = "已将 $count 张自动归档照片退回待整理"
            }
        }
    }

    fun dismissAutoConfirmedBatchBanner(batchId: String) {
        viewModelScope.launch {
            settingsRepo.setDismissedAutoBatchId(batchId)
        }
    }

    // --- Scanning & Cloud actions ---

    fun startScan(forceReanalyze: Boolean = false) {
        viewModelScope.launch {
            val result = app.scanManager.scanPhotos(forceReanalyze = forceReanalyze)
            if (result.lastSummary.isNotBlank()) {
                _snackbarMessage.value = result.lastSummary
            }
        }
    }

    fun reclassifyLocally() {
        viewModelScope.launch {
            val count = app.scanManager.reclassifyAllLocally()
            _snackbarMessage.value = "已按最新分类规则完成本地重匹配（更新 $count 张）"
        }
    }

    fun runCloudFallback() {
        viewModelScope.launch {
            val summary = app.scanManager.runCloudFallback()
            _snackbarMessage.value = summary
        }
    }

    fun resetConnectionTestState() {
        _connectionTestState.value = ConnectionTestUiState.Idle
    }

    fun testAndEnableCloudConfig(draftConfig: CloudConfig) {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestUiState.Testing
            val testResult = app.cloudVisionClient.testConnection(draftConfig)
            _connectionTestState.value = ConnectionTestUiState.Completed(testResult)
            if (testResult.success) {
                val savedConfig = draftConfig.copy(
                    enabled = true,
                    strategyMode = CloudStrategyMode.CONTACT_SHEET_FALLBACK,
                    baseUrl = draftConfig.baseUrl.trim(),
                    apiKey = draftConfig.apiKey.trim(),
                    model = draftConfig.model.trim()
                )
                settingsRepo.updateCloudConfig(savedConfig)
                _snackbarMessage.value = "云端 AI 视觉增强已启用（${savedConfig.activeProviderShortName} · ${savedConfig.model}）"
            }
        }
    }

    fun runAutoClusterProposals() {
        viewModelScope.launch {
            if (_isClusteringProposals.value) return@launch
            _isClusteringProposals.value = true
            try {
                val outcome = app.scanManager.proposeNewCategoriesWithCloud()
                _aiClusterProposals.value = outcome.proposals
                if (outcome.proposals.isEmpty()) {
                    _snackbarMessage.value = outcome.errorMessage ?: "暂未生成新的聚类建议"
                } else {
                    val skippedNote = if (outcome.skippedPrivateCount > 0) {
                        "（已自动跳过 ${outcome.skippedPrivateCount} 张敏感照片）"
                    } else ""
                    _snackbarMessage.value = "已基于 ${outcome.analyzedCount} 张照片发现 ${outcome.proposals.size} 个新分类$skippedNote"
                }
            } finally {
                _isClusteringProposals.value = false
            }
        }
    }

    fun acceptClusterProposal(proposal: CloudClusterProposal) {
        viewModelScope.launch {
            val moved = app.scanManager.applyClusterProposal(proposal)
            _aiClusterProposals.value = _aiClusterProposals.value.filterNot { it.proposalId == proposal.proposalId }
            _snackbarMessage.value = "已新建分类「${proposal.categoryName}」并归档 $moved 张照片"
        }
    }

    fun dismissClusterProposal(proposalId: String) {
        _aiClusterProposals.value = _aiClusterProposals.value.filterNot { it.proposalId == proposalId }
    }

    // --- Sync & Cleanup actions ---

    fun syncToSystemAlbums(mainCategoryFilter: String? = null) {
        viewModelScope.launch {
            val result = app.syncManager.syncToSystemAlbums(mainCategoryFilter = mainCategoryFilter)
            handleSyncOrConsentResult(
                result = result,
                retryAction = PendingMediaConsentAction.SyncSystemAlbums(
                    mainCategoryFilter = mainCategoryFilter,
                    confirmedOnly = false
                )
            )
        }
    }

    fun syncConfirmedToSystemAlbums() {
        viewModelScope.launch {
            val result = app.syncManager.syncToSystemAlbums(mainCategoryFilter = null, confirmedOnly = true)
            handleSyncOrConsentResult(
                result = result,
                retryAction = PendingMediaConsentAction.SyncSystemAlbums(
                    mainCategoryFilter = null,
                    confirmedOnly = true
                )
            )
        }
    }

    fun undoSync(batchId: String? = null) {
        viewModelScope.launch {
            val result = app.syncManager.undoSyncBatch(batchId = batchId)
            handleSyncOrConsentResult(
                result = result,
                retryAction = PendingMediaConsentAction.UndoSyncBatch(batchId = batchId)
            )
        }
    }

    private fun handleSyncOrConsentResult(
        result: com.photoorganizer.app.domain.sync.SyncActionResult,
        retryAction: PendingMediaConsentAction
    ) {
        if (result.pendingWriteConsentUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pi = app.syncManager.createBatchWriteRequest(result.pendingWriteConsentUris)
                _pendingMediaConsent.value = PendingMediaConsentRequest(
                    pendingIntent = pi,
                    action = retryAction
                )
            }.onFailure {
                _snackbarMessage.value = "无法发起系统相册写入授权，请在设置中开启所有文件访问权限"
            }
            return
        }
        if (result.message.isNotBlank()) {
            _snackbarMessage.value = result.message
        }
    }

    fun onMediaConsentResult(approved: Boolean) {
        val request = _pendingMediaConsent.value ?: return
        _pendingMediaConsent.value = null
        viewModelScope.launch {
            when (val action = request.action) {
                is PendingMediaConsentAction.TrashPhotos -> {
                    if (approved) {
                        val result = app.syncManager.completeTrashAfterConsent(
                            requestedMediaIds = action.mediaIds,
                            alreadyCleanedCount = action.alreadyCleanedCount
                        )
                        _snackbarMessage.value = result.message
                    } else {
                        _snackbarMessage.value = "已取消移入回收站"
                    }
                }
                is PendingMediaConsentAction.SyncSystemAlbums -> {
                    if (approved) {
                        val result = app.syncManager.syncToSystemAlbums(
                            mainCategoryFilter = action.mainCategoryFilter,
                            confirmedOnly = action.confirmedOnly,
                            skipPermissionPrecheck = true
                        )
                        _snackbarMessage.value = result.message
                    } else {
                        _snackbarMessage.value = "已取消系统相册同步"
                    }
                }
                is PendingMediaConsentAction.UndoSyncBatch -> {
                    if (approved) {
                        val result = app.syncManager.undoSyncBatch(
                            batchId = action.batchId,
                            skipPermissionPrecheck = true
                        )
                        _snackbarMessage.value = result.message
                    } else {
                        _snackbarMessage.value = "已取消撤销同步"
                    }
                }
            }
        }
    }

    fun onMediaConsentLaunchFailed() {
        _pendingMediaConsent.value = null
        _snackbarMessage.value = "无法打开系统授权弹窗，请稍后重试"
    }

    fun reassignPhotoCategory(photo: PhotoEntity, newMain: String, newSub: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val tokens = CjkTokenizer.buildSearchTokens(
                photo.fileName,
                photo.sourceAppLabel,
                newMain,
                newSub,
                photo.ocrText,
                photo.imageLabels
            )
            val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                currentSyncStatus = photo.syncStatus,
                syncedPath = photo.syncedPath,
                newMainCategory = newMain
            )
            photoDao.updateManualCategory(photo.mediaId, newMain, newSub, tokens, nextSyncStatus)
            _snackbarMessage.value = "已归入「$newMain」"
        }
    }

    fun updatePhotoSubTag(photo: PhotoEntity, rawSubTag: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleaned = DynamicSubTagAggregator.sanitizeSubTag(rawSubTag)
            val tokens = CjkTokenizer.buildSearchTokens(
                photo.fileName,
                photo.sourceAppLabel,
                photo.mainCategory,
                cleaned,
                photo.ocrText,
                photo.imageLabels
            )
            photoDao.updateSubTag(photo.mediaId, cleaned, tokens)
            _snackbarMessage.value = if (cleaned.isNotEmpty()) {
                "已更新子标签为「$cleaned」"
            } else {
                "已清空该照片的子标签"
            }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            if (_updateCheckState.value is UpdateCheckUiState.Checking) return@launch
            _updateCheckState.value = UpdateCheckUiState.Checking
            val current = BuildConfig.VERSION_NAME
            when (val result = app.updateChecker.checkLatestRelease(current)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateCheckState.value = UpdateCheckUiState.UpdateAvailable(
                        currentVersion = result.currentVersion,
                        release = result.release
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateCheckState.value = UpdateCheckUiState.UpToDate(result.latestTag)
                    _snackbarMessage.value = "当前已是最新版本 (v$current)"
                }
                is UpdateCheckResult.Error -> {
                    _updateCheckState.value = UpdateCheckUiState.Error(result.message)
                    _snackbarMessage.value = result.message
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        if (_updateCheckState.value is UpdateCheckUiState.UpdateAvailable) {
            _updateCheckState.value = UpdateCheckUiState.Idle
        }
    }

    fun togglePhotoPrivacy(photo: PhotoEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !photo.isPrivateLocalOnly
            val reason = if (next) "已手动设为仅本地处理" else null
            photoDao.updatePrivacyFlag(photo.mediaId, next, reason)
            _snackbarMessage.value = if (next) "已设为仅本地处理（不会上传云端）" else "已取消仅本地处理标记"
        }
    }

    fun deletePhotosByIds(mediaIds: Set<Long>) {
        viewModelScope.launch {
            val targets = allPhotos.value.filter { it.mediaId in mediaIds }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val prep = app.syncManager.prepareTrashRequest(targets)
                if (prep.pendingIntent != null) {
                    _pendingMediaConsent.value = PendingMediaConsentRequest(
                        pendingIntent = prep.pendingIntent,
                        action = PendingMediaConsentAction.TrashPhotos(
                            mediaIds = prep.requestedMediaIds,
                            alreadyCleanedCount = prep.alreadyMissingCleanedCount
                        )
                    )
                } else if (!prep.message.isNullOrBlank()) {
                    _snackbarMessage.value = prep.message
                }
            } else {
                val result = app.syncManager.deletePhotosLegacy(targets)
                _snackbarMessage.value = result.message
            }
        }
    }

    // --- Category & Preset Pack management ---

    fun createCustomCategory(
        name: String,
        descriptionAndKeywords: String,
        rematchImmediately: Boolean
    ) {
        viewModelScope.launch {
            val cleanName = name.trim()
            if (cleanName.isEmpty()) return@launch
            val descClean = descriptionAndKeywords.trim()
            val keywords = CategoryTaxonomyHelper.extractDescriptionTokens(descClean)
                .ifEmpty { listOf(cleanName) }

            val existing = categoryDao.getAllOnce()
            val nextMainOrder = (existing.maxOfOrNull { it.mainOrder } ?: 8) + 1
            val entity = CategoryDefinitionEntity(
                id = "custom_${System.currentTimeMillis()}",
                mainCategory = cleanName,
                subCategory = cleanName,
                mainOrder = nextMainOrder,
                subOrder = 1,
                keywordsCsv = keywords.joinToString(", "),
                description = descClean,
                isUserCustom = true,
                isEnabled = true
            )
            categoryDao.upsert(entity)
            if (rematchImmediately) {
                val updated = app.scanManager.reclassifyAllLocally()
                _snackbarMessage.value = "已创建「$cleanName」并重新匹配 $updated 张照片"
            } else {
                _snackbarMessage.value = "已创建自定义分类「$cleanName」"
            }
        }
    }

    fun updateCategoryRule(
        entity: CategoryDefinitionEntity,
        newSubName: String,
        newKeywordsCsv: String,
        newDescription: String = entity.description
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val trimmedSub = newSubName.trim().ifEmpty { entity.subCategory }
            categoryDao.upsert(
                entity.copy(
                    subCategory = trimmedSub,
                    keywordsCsv = newKeywordsCsv.trim(),
                    description = newDescription.trim()
                )
            )
            _snackbarMessage.value = "已保存「$trimmedSub」规则"
        }
    }

    fun renameMainCategory(oldMain: String, newMain: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanNew = newMain.trim()
            if (cleanNew.isEmpty() || cleanNew == oldMain) return@launch
            categoryDao.renameMainCategory(oldMain, cleanNew)
            val affected = photoDao.getByMainCategoryOnce(oldMain)
            for (photo in affected) {
                val nextSyncStatus = SyncStateReconciler.afterCategoryChange(
                    currentSyncStatus = photo.syncStatus,
                    syncedPath = photo.syncedPath,
                    newMainCategory = cleanNew
                )
                photoDao.update(
                    photo.copy(
                        mainCategory = cleanNew,
                        syncStatus = nextSyncStatus
                    )
                )
            }
            if (_selectedMainCategory.value == oldMain) {
                _selectedMainCategory.value = cleanNew
            }
            _snackbarMessage.value = "已重命名为「$cleanNew」"
        }
    }

    fun addSubCategory(mainCategory: String, subCategory: String, keywordsCsv: String, description: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = categoryDao.getAllOnce()
            val sameMain = existing.filter { it.mainCategory == mainCategory }
            val mainOrder = sameMain.firstOrNull()?.mainOrder ?: (existing.maxOfOrNull { it.mainOrder } ?: 8) + 1
            val subOrder = (sameMain.maxOfOrNull { it.subOrder } ?: 0) + 1
            val id = "custom_${System.currentTimeMillis()}"
            categoryDao.upsert(
                CategoryDefinitionEntity(
                    id = id,
                    mainCategory = mainCategory.trim(),
                    subCategory = subCategory.trim(),
                    mainOrder = mainOrder,
                    subOrder = subOrder,
                    keywordsCsv = keywordsCsv.trim(),
                    description = description.trim(),
                    isUserCustom = true,
                    isEnabled = true
                )
            )
            _snackbarMessage.value = "已新增子分类「${subCategory.trim()}」"
        }
    }

    fun toggleCategoryEnabled(entity: CategoryDefinitionEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.setEnabled(entity.id, enabled)
        }
    }

    fun toggleMainCategoryEnabled(mainCategory: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.setMainCategoryEnabled(mainCategory, enabled)
        }
    }

    fun deleteCategory(entity: CategoryDefinitionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.deleteById(entity.id)
            _snackbarMessage.value = "已删除分类「${entity.subCategory}」"
        }
    }

    fun deleteMainCategory(mainCategory: String) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.deleteByMainCategory(mainCategory)
            photoDao.moveCategoryPhotosToPending(mainCategory)
            if (_selectedMainCategory.value == mainCategory) {
                _selectedMainCategory.value = null
            }
            _snackbarMessage.value = "已删除分类「$mainCategory」，照片已回到待整理"
        }
    }

    fun applyPresetPack(pack: CategoryPresetPack, rematchImmediately: Boolean = true) {
        viewModelScope.launch {
            categoryDao.deleteBuiltInCategories()
            categoryDao.upsertAll(pack.rules().map { CategoryDefinitionEntity.fromRule(it) })
            settingsRepo.setActivePresetPack(pack.id)
            if (rematchImmediately && totalPhotoCount.value > 0) {
                val updated = app.scanManager.reclassifyAllLocally()
                _snackbarMessage.value = "已切换为「${pack.displayName}」并重匹配 $updated 张照片"
            } else {
                _snackbarMessage.value = "已切换为「${pack.displayName}」（已保留自定义分类）"
            }
        }
    }

    // --- App Settings ---

    fun setScanRoot(root: String, enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setScanRoot(root, enabled) }
    }

    fun addCustomScanDir(dir: String) {
        viewModelScope.launch { settingsRepo.addCustomScanDir(dir) }
    }

    fun removeCustomScanDir(dir: String) {
        viewModelScope.launch { settingsRepo.removeCustomScanDir(dir) }
    }

    fun setSkipHiddenAndCache(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setSkipHiddenAndCache(enabled) }
    }

    fun setPrivacyShieldEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setPrivacyShieldEnabled(enabled) }
    }

    fun setAutoBackgroundScanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAutoBackgroundScanEnabled(enabled)
            IncrementalScanWorker.schedule(app, enabled)
        }
    }

    fun updateCloudConfig(config: CloudConfig) {
        viewModelScope.launch {
            settingsRepo.updateCloudConfig(config)
            _snackbarMessage.value = "智能识别配置已保存"
        }
    }
}
