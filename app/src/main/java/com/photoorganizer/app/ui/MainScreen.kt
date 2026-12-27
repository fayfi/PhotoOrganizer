package com.photoorganizer.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.DynamicSubTagAggregator
import com.photoorganizer.app.ui.components.AiEngineBottomSheet
import com.photoorganizer.app.ui.components.AutoConfirmedReviewBottomSheet
import com.photoorganizer.app.ui.components.CreateCategoryBottomSheet
import com.photoorganizer.app.ui.components.ManageCategoriesBottomSheet
import com.photoorganizer.app.ui.components.PhotoViewerDialog
import com.photoorganizer.app.ui.components.QuickCategoryPickerBottomSheet
import com.photoorganizer.app.ui.screens.AlbumsScreen
import com.photoorganizer.app.ui.screens.CleanupScreen
import com.photoorganizer.app.ui.screens.SearchScreen
import com.photoorganizer.app.ui.screens.SettingsScreen
import com.photoorganizer.app.ui.theme.EditorialTheme

enum class MainTab(val label: String, val icon: ImageVector) {
    ALBUMS("相册", Icons.Outlined.PhotoLibrary),
    SEARCH("搜图", Icons.Outlined.Search),
    CLEANUP("清理", Icons.Outlined.CleaningServices),
    SETTINGS("设置", Icons.Outlined.Settings)
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    hasMediaReadPermission: Boolean,
    hasAllFilesAccess: Boolean,
    onRequestMediaReadPermission: () -> Unit,
    onOpenAllFilesAccessSettings: () -> Unit
) {
    val colors = EditorialTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val allPhotos by viewModel.allPhotos.collectAsStateWithLifecycle()
    val pendingInboxPhotos by viewModel.pendingInboxPhotos.collectAsStateWithLifecycle()
    val recommendedPendingCount by viewModel.recommendedPendingCount.collectAsStateWithLifecycle()
    val latestAutoConfirmedBatch by viewModel.latestAutoConfirmedBatch.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalPhotoCount.collectAsStateWithLifecycle()
    val confirmedPendingSyncCount by viewModel.confirmedPendingSyncCount.collectAsStateWithLifecycle()
    val confirmedOutOfSyncCount by viewModel.confirmedOutOfSyncCount.collectAsStateWithLifecycle()
    val pendingMediaConsent by viewModel.pendingMediaConsent.collectAsStateWithLifecycle()
    val visibleAlbumCards by viewModel.visibleAlbumCards.collectAsStateWithLifecycle()
    val allAlbumCards by viewModel.allMainCategoryCards.collectAsStateWithLifecycle()
    val hiddenEmptyNames by viewModel.hiddenEmptyCategoryNames.collectAsStateWithLifecycle()
    val selectedMain by viewModel.selectedMainCategory.collectAsStateWithLifecycle()
    val selectedSub by viewModel.selectedSubCategory.collectAsStateWithLifecycle()
    val selectedPhotos by viewModel.selectedCategoryPhotos.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val duplicatesState by viewModel.duplicatesState.collectAsStateWithLifecycle()
    val syncBatches by viewModel.syncBatches.collectAsStateWithLifecycle()
    val cloudCandidateCount by viewModel.cloudCandidateCount.collectAsStateWithLifecycle()
    val connectionTestState by viewModel.connectionTestState.collectAsStateWithLifecycle()
    val aiClusterProposals by viewModel.aiClusterProposals.collectAsStateWithLifecycle()
    val isClusteringProposals by viewModel.isClusteringProposals.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.ALBUMS) }
    var viewingPhotoId by remember { mutableStateOf<Long?>(null) }
    var showAllFilesRationale by remember { mutableStateOf(false) }

    // Shared modal bottom sheets
    var showAiEngineSheet by remember { mutableStateOf(false) }
    var aiEngineHintBanner by remember { mutableStateOf<String?>(null) }
    var showCreateCategorySheet by remember { mutableStateOf(false) }
    var showManageCategoriesSheet by remember { mutableStateOf(false) }
    var showAutoConfirmedSheet by remember { mutableStateOf(false) }
    var dismissedCleanupGroupCount by remember { mutableStateOf<Int?>(null) }
    var reassigningPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

    val viewingPhoto = remember(viewingPhotoId, allPhotos) {
        viewingPhotoId?.let { id -> allPhotos.firstOrNull { it.mediaId == id } }
    }
    val viewingPhotoAlbumSubTags = remember(viewingPhoto, allPhotos) {
        if (viewingPhoto == null) emptyList()
        else DynamicSubTagAggregator.aggregate(
            allPhotos.filter { it.mainCategory == viewingPhoto.mainCategory }
        ).map { it.tag }
    }

    val mediaConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onMediaConsentResult(approved = result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingMediaConsent) {
        val request = pendingMediaConsent ?: return@LaunchedEffect
        runCatching {
            mediaConsentLauncher.launch(
                IntentSenderRequest.Builder(request.pendingIntent.intentSender).build()
            )
        }.onFailure {
            viewModel.onMediaConsentLaunchFailed()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    fun guardReadThen(action: () -> Unit) {
        if (hasMediaReadPermission) action() else onRequestMediaReadPermission()
    }

    fun guardAllFilesThen(action: () -> Unit) {
        if (hasAllFilesAccess) action() else showAllFilesRationale = true
    }

    fun guardMediaWriteThen(action: () -> Unit) {
        // On Android 11+ (API 30+), write/sync/undo works silently with MANAGE_EXTERNAL_STORAGE
        // OR falls back to a single unified MediaStore.createWriteRequest batch consent dialog.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || hasAllFilesAccess) {
            action()
        } else {
            showAllFilesRationale = true
        }
    }

    fun openAiEngine(hint: String? = null) {
        aiEngineHintBanner = hint
        viewModel.resetConnectionTestState()
        showAiEngineSheet = true
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.showMessage("无法打开下载链接，请稍后重试")
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val layoutTier = resolveLayoutTier(maxWidth)
        val showBottomPill = !layoutTier.isTabletLandscape &&
            !(currentTab == MainTab.ALBUMS && selectedMain != null)

        Scaffold(
            containerColor = colors.background,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (showBottomPill) 82.dp else 12.dp)
                )
            }
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Minimalist 62dp warm NavigationRail ONLY on Tablet Landscape (>= 840dp)
                    if (layoutTier.isTabletLandscape) {
                        MinimalistWarmNavRail(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        when (currentTab) {
                            MainTab.ALBUMS -> AlbumsScreen(
                                layoutTier = layoutTier,
                                visibleCards = visibleAlbumCards,
                                hiddenEmptyCount = hiddenEmptyNames.size,
                                pendingInboxPhotos = pendingInboxPhotos,
                                recommendedPendingCount = recommendedPendingCount,
                                latestAutoConfirmedBatch = latestAutoConfirmedBatch,
                                duplicateGroupCount = duplicatesState.totalGroupCount,
                                reclaimableDuplicateBytes = duplicatesState.reclaimableBytes,
                                isCleanupBannerDismissed = dismissedCleanupGroupCount == duplicatesState.totalGroupCount,
                                aiClusterProposals = aiClusterProposals,
                                isClusteringProposals = isClusteringProposals,
                                selectedMainCategory = selectedMain,
                                selectedSubCategory = selectedSub,
                                selectedPhotos = selectedPhotos,
                                allPhotos = allPhotos,
                                totalCount = totalCount,
                                confirmedPendingSyncCount = confirmedPendingSyncCount,
                                confirmedOutOfSyncCount = confirmedOutOfSyncCount,
                                scanProgress = scanProgress,
                                cloudConfig = settings.cloudConfig,
                                onOpenAiEngine = { openAiEngine(null) },
                                onSelectMainCategory = viewModel::selectMainCategory,
                                onSelectSubCategory = viewModel::selectSubCategory,
                                onStartScan = { guardReadThen { viewModel.startScan(forceReanalyze = false) } },
                                onConfirmPendingPhoto = viewModel::confirmPendingPhoto,
                                onConfirmRecommendedPending = viewModel::confirmRecommendedPendingPhotos,
                                onReassignPendingPhoto = { photo -> reassigningPhoto = photo },
                                onOpenAutoConfirmedReview = { showAutoConfirmedSheet = true },
                                onDismissAutoConfirmedBanner = { batchId ->
                                    viewModel.dismissAutoConfirmedBatchBanner(batchId)
                                },
                                onOpenCleanupTab = { currentTab = MainTab.CLEANUP },
                                onDismissCleanupBanner = {
                                    dismissedCleanupGroupCount = duplicatesState.totalGroupCount
                                },
                                onRunAiAutoCluster = {
                                    if (!settings.cloudConfig.isConfigured) {
                                        openAiEngine("配置视觉模型后，即可分析待整理照片并自动发现新分类。")
                                    } else {
                                        viewModel.runAutoClusterProposals()
                                    }
                                },
                                onAcceptClusterProposal = viewModel::acceptClusterProposal,
                                onDismissClusterProposal = viewModel::dismissClusterProposal,
                                onOpenCreateCategory = { showCreateCategorySheet = true },
                                onOpenManageCategories = { showManageCategoriesSheet = true },
                                onSyncConfirmed = { guardMediaWriteThen { viewModel.syncConfirmedToSystemAlbums() } },
                                onSyncCategory = { cat -> guardMediaWriteThen { viewModel.syncToSystemAlbums(cat) } },
                                onRenameMainCategory = viewModel::renameMainCategory,
                                onDeleteMainCategory = viewModel::deleteMainCategory,
                                onOpenPhoto = { photo -> viewingPhotoId = photo.mediaId }
                            )

                            MainTab.SEARCH -> SearchScreen(
                                layoutTier = layoutTier,
                                query = searchQuery,
                                results = searchResults,
                                totalIndexedCount = totalCount,
                                visibleCategoryNames = visibleAlbumCards.map { it.mainCategory },
                                onQueryChange = viewModel::updateSearchQuery,
                                onOpenPhoto = { photo -> viewingPhotoId = photo.mediaId }
                            )

                            MainTab.CLEANUP -> CleanupScreen(
                                layoutTier = layoutTier,
                                duplicatesState = duplicatesState,
                                onDeleteSelected = { ids ->
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        viewModel.deletePhotosByIds(ids)
                                    } else {
                                        guardAllFilesThen { viewModel.deletePhotosByIds(ids) }
                                    }
                                }
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                layoutTier = layoutTier,
                                settings = settings,
                                distinctCategoryCount = allAlbumCards.size,
                                syncBatches = syncBatches,
                                cloudCandidateCount = cloudCandidateCount,
                                hasMediaReadPermission = hasMediaReadPermission,
                                hasAllFilesAccess = hasAllFilesAccess,
                                isScanning = scanProgress.isScanning,
                                updateCheckState = updateCheckState,
                                onSelectThemeMode = viewModel::setThemeMode,
                                onOpenAiEngine = { openAiEngine(null) },
                                onOpenManageCategories = { showManageCategoriesSheet = true },
                                onRequestReadPermission = onRequestMediaReadPermission,
                                onRequestAllFilesAccess = { showAllFilesRationale = true },
                                onSetScanRoot = viewModel::setScanRoot,
                                onAddCustomScanDir = viewModel::addCustomScanDir,
                                onRemoveCustomScanDir = viewModel::removeCustomScanDir,
                                onSetSkipHidden = viewModel::setSkipHiddenAndCache,
                                onSetAutoBackgroundScan = viewModel::setAutoBackgroundScanEnabled,
                                onRunCloudFallback = {
                                    if (!settings.cloudConfig.isConfigured) {
                                        openAiEngine("请先填写 API Key 并启用云端识别，即可开始批量精修。")
                                    } else {
                                        viewModel.runCloudFallback()
                                    }
                                },
                                onForceFullScan = { guardReadThen { viewModel.startScan(forceReanalyze = true) } },
                                onUndoBatch = { batchId -> guardMediaWriteThen { viewModel.undoSync(batchId) } },
                                onCheckForUpdates = viewModel::checkForUpdates,
                                onDismissUpdateDialog = viewModel::dismissUpdateDialog,
                                onOpenUpdateDownloadUrl = ::openExternalUrl
                            )
                        }
                    }
                }

                // Floating translucent pill bottom nav on Phone Portrait (<560dp) & Tablet Portrait (560..839dp)
                if (showBottomPill) {
                    FloatingPillBottomBar(
                        currentTab = currentTab,
                        onSelectTab = { currentTab = it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .let { base ->
                                if (layoutTier.isTabletPortrait) {
                                    base
                                        .padding(vertical = 14.dp)
                                        .width(280.dp)
                                } else {
                                    base
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .fillMaxWidth()
                                }
                            }
                    )
                }
            }
        }

        // Photo Viewer with 1-tap sub-tag editing
        if (viewingPhoto != null) {
            PhotoViewerDialog(
                photo = viewingPhoto,
                categories = categories,
                albumSubTags = viewingPhotoAlbumSubTags,
                layoutTier = layoutTier,
                onDismiss = { viewingPhotoId = null },
                onReassignCategory = { newMain, newSub ->
                    viewModel.reassignPhotoCategory(viewingPhoto, newMain, newSub)
                },
                onUpdateSubTag = { newTag ->
                    viewModel.updatePhotoSubTag(viewingPhoto, newTag)
                },
                onRequestCreateCategory = { showCreateCategorySheet = true },
                onTogglePrivacy = { viewModel.togglePhotoPrivacy(viewingPhoto) },
                onCopiedText = { msg -> viewModel.showMessage(msg) }
            )
        }

        // Direct-access AI Engine ModalBottomSheet (maxWidth 480dp on >= 560dp)
        if (showAiEngineSheet) {
            AiEngineBottomSheet(
                currentConfig = settings.cloudConfig,
                privacyShieldEnabled = settings.privacyShieldEnabled,
                connectionTestState = connectionTestState,
                hintBanner = aiEngineHintBanner,
                constrainWidth = layoutTier.isTabletOrLarger,
                onDismiss = {
                    showAiEngineSheet = false
                    aiEngineHintBanner = null
                },
                onPrivacyShieldChange = viewModel::setPrivacyShieldEnabled,
                onResetTestState = viewModel::resetConnectionTestState,
                onSaveConfig = viewModel::updateCloudConfig,
                onTestAndEnable = viewModel::testAndEnableCloudConfig
            )
        }

        // Create Custom Category ModalBottomSheet (maxWidth 480dp on >= 560dp)
        if (showCreateCategorySheet) {
            CreateCategoryBottomSheet(
                constrainWidth = layoutTier.isTabletOrLarger,
                onDismiss = { showCreateCategorySheet = false },
                onCreate = { name, desc, rematch ->
                    viewModel.createCustomCategory(name, desc, rematch)
                }
            )
        }

        // Auto-Confirmed Batch Spot-Check ModalBottomSheet
        val activeAutoBatch = latestAutoConfirmedBatch
        if (showAutoConfirmedSheet && activeAutoBatch != null) {
            AutoConfirmedReviewBottomSheet(
                batch = activeAutoBatch,
                constrainWidth = layoutTier.isTabletOrLarger,
                onDismiss = { showAutoConfirmedSheet = false },
                onOpenPhoto = { photo -> viewingPhotoId = photo.mediaId },
                onReassignPhoto = { photo -> reassigningPhoto = photo },
                onRevertBatch = { batchId ->
                    viewModel.revertAutoConfirmedBatch(batchId)
                }
            )
        }

        // Quick Category Picker (from Triage Inbox "改类")
        reassigningPhoto?.let { photo ->
            QuickCategoryPickerBottomSheet(
                title = "改类 · 选择目标相册",
                currentMain = photo.mainCategory,
                currentSub = photo.subCategory,
                categories = categories,
                constrainWidth = layoutTier.isTabletOrLarger,
                onDismiss = { reassigningPhoto = null },
                onSelect = { main, sub ->
                    viewModel.reassignPhotoCategory(photo, main, sub)
                    reassigningPhoto = null
                },
                onRequestCreateCategory = {
                    reassigningPhoto = null
                    showCreateCategorySheet = true
                }
            )
        }

        // Manage Categories & Preset Packs ModalBottomSheet
        if (showManageCategoriesSheet) {
            ManageCategoriesBottomSheet(
                activePresetPackId = settings.activePresetPackId,
                allCards = allAlbumCards,
                constrainWidth = layoutTier.isTabletOrLarger,
                isClusteringProposals = isClusteringProposals,
                isScanning = scanProgress.isScanning,
                onDismiss = { showManageCategoriesSheet = false },
                onApplyPresetPack = { pack -> viewModel.applyPresetPack(pack, rematchImmediately = true) },
                onCreateCategory = { showCreateCategorySheet = true },
                onRunAiAutoCluster = {
                    if (!settings.cloudConfig.isConfigured) {
                        openAiEngine("配置视觉模型后，即可分析待整理照片并自动发现新分类。")
                    } else {
                        viewModel.runAutoClusterProposals()
                    }
                },
                onReclassifyLocally = viewModel::reclassifyLocally,
                onToggleMainEnabled = viewModel::toggleMainCategoryEnabled,
                onRenameMainCategory = viewModel::renameMainCategory,
                onDeleteMainCategory = viewModel::deleteMainCategory
            )
        }
    }

    if (showAllFilesRationale) {
        AlertDialog(
            onDismissRequest = { showAllFilesRationale = false },
            containerColor = colors.card,
            title = { Text("需要开启「所有文件访问权限」", color = colors.ink) },
            text = {
                Text(
                    text = "为将确认后的照片整理到系统相册（Pictures/拾光分类/<分类名>/）、支持一键还原或安全清理重复照片，Android 系统需要你授予「拾光分类」所有文件访问权限。\n\n仅扫描和在应用内预览分类不需要此权限。",
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAllFilesRationale = false
                        onOpenAllFilesAccessSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("前往系统设置开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAllFilesRationale = false }) {
                    Text("暂不开启", color = colors.muted)
                }
            }
        )
    }
}

@Composable
private fun MinimalistWarmNavRail(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = EditorialTheme.colors
    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(62.dp)
                .fillMaxHeight()
                .background(colors.railSurface)
                .padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            MainTab.entries.forEach { tab ->
                val selected = currentTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.accentSoft else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) colors.accent else colors.muted,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.accent else colors.muted,
                        maxLines = 1
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.border)
        )
    }
}

@Composable
private fun FloatingPillBottomBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = EditorialTheme.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colors.navPillSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .shadow(
                elevation = if (colors.isDark) 10.dp else 14.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = Color.Black.copy(alpha = 0.14f)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = currentTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.accentSoft else Color.Transparent)
                        .clickable { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) colors.accent else colors.muted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.accent else colors.muted
                        )
                    }
                }
            }
        }
    }
}
