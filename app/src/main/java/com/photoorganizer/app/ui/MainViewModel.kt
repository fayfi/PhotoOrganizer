package com.photoorganizer.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.photoorganizer.app.PhotoOrganizerApp
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncBatchSummary
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.domain.classifier.CjkTokenizer
import com.photoorganizer.app.domain.classifier.DefaultCategories
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.dedup.DuplicateGroup
import com.photoorganizer.app.domain.dedup.PhotoSimilarityItem
import com.photoorganizer.app.domain.dedup.SimilarityGrouper
import com.photoorganizer.app.domain.scanner.IncrementalScanWorker
import com.photoorganizer.app.domain.scanner.ScanProgress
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainCategoryCardModel(
    val mainCategory: String,
    val totalCount: Int,
    val pendingSyncCount: Int,
    val previewPhotos: List<PhotoEntity>
)

data class DuplicateSummaryState(
    val exactGroups: List<DuplicateGroup> = emptyList(),
    val similarGroups: List<DuplicateGroup> = emptyList()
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

    val mainCategoryCards: StateFlow<List<MainCategoryCardModel>> = combine(
        categories,
        allPhotos
    ) { defs, photos ->
        val orderedMains = defs
            .sortedBy { it.mainOrder }
            .map { it.mainCategory }
            .distinct()
            .ifEmpty { DefaultCategories.MAIN_CATEGORIES }

        val grouped = photos.groupBy { it.mainCategory }
        orderedMains.map { main ->
            val list = grouped[main].orEmpty()
            MainCategoryCardModel(
                mainCategory = main,
                totalCount = list.size,
                pendingSyncCount = list.count { it.syncStatus == "VIRTUAL" },
                previewPhotos = list.take(4)
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DefaultCategories.MAIN_CATEGORIES.map {
            MainCategoryCardModel(it, 0, 0, emptyList())
        }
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
        val targetMain = main ?: DefaultCategories.MAIN_CATEGORIES.first()
        photos.filter { photo ->
            photo.mainCategory == targetMain && (sub == null || photo.subCategory == sub)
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

    // Duplicate & similar grouping state
    val duplicatesState: StateFlow<DuplicateSummaryState> = allPhotos
        .map { photos ->
            val items = photos.map {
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

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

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
            _snackbarMessage.value = "已按最新关键词完成本地重分类（更新 $count 张）"
        }
    }

    fun runCloudFallback() {
        viewModelScope.launch {
            val summary = app.scanManager.runCloudFallback()
            _snackbarMessage.value = summary
        }
    }

    fun syncToSystemAlbums(mainCategoryFilter: String? = null) {
        viewModelScope.launch {
            val result = app.syncManager.syncToSystemAlbums(mainCategoryFilter)
            _snackbarMessage.value = result.message
        }
    }

    fun undoSync(batchId: String? = null) {
        viewModelScope.launch {
            val result = app.syncManager.undoSyncBatch(batchId)
            _snackbarMessage.value = result.message
        }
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
            photoDao.updateManualCategory(photo.mediaId, newMain, newSub, tokens)
            _snackbarMessage.value = "已修改分类为「$newMain / $newSub」"
        }
    }

    fun togglePhotoPrivacy(photo: PhotoEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !photo.isPrivateLocalOnly
            val reason = if (next) "用户手动开启隐私保护" else null
            photoDao.updatePrivacyFlag(photo.mediaId, next, reason)
            _snackbarMessage.value = if (next) "已设为仅本地隐私保护（绝不上传云端）" else "已取消隐私保护标记"
        }
    }

    fun deletePhotosByIds(mediaIds: Set<Long>) {
        viewModelScope.launch {
            val targets = allPhotos.value.filter { it.mediaId in mediaIds }
            val result = app.syncManager.deletePhotos(targets)
            _snackbarMessage.value = result.message
        }
    }

    fun updateCategoryRule(entity: CategoryDefinitionEntity, newSubName: String, newKeywordsCsv: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val trimmedSub = newSubName.trim().ifEmpty { entity.subCategory }
            categoryDao.upsert(
                entity.copy(
                    subCategory = trimmedSub,
                    keywordsCsv = newKeywordsCsv.trim()
                )
            )
            _snackbarMessage.value = "已保存「$trimmedSub」规则，点击下方按钮可立即本地重分类"
        }
    }

    fun addSubCategory(mainCategory: String, subCategory: String, keywordsCsv: String) {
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
                    isUserCustom = true
                )
            )
            _snackbarMessage.value = "已新增子类「${subCategory.trim()}」"
        }
    }

    fun deleteCustomCategory(entity: CategoryDefinitionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            categoryDao.deleteById(entity.id)
            _snackbarMessage.value = "已删除自定义子类「${entity.subCategory}」"
        }
    }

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
        viewModelScope.launch { settingsRepo.updateCloudConfig(config) }
    }
}
