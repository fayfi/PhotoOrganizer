package com.photoorganizer.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photoorganizer.app.ui.components.PhotoViewerDialog
import com.photoorganizer.app.ui.screens.AlbumsScreen
import com.photoorganizer.app.ui.screens.CleanupScreen
import com.photoorganizer.app.ui.screens.SearchScreen
import com.photoorganizer.app.ui.screens.SettingsScreen

enum class MainTab(val label: String, val icon: ImageVector) {
    ALBUMS("相册分类", Icons.Default.PhotoLibrary),
    SEARCH("以文搜图", Icons.Default.Search),
    CLEANUP("重复清理", Icons.Default.CleaningServices),
    SETTINGS("设置", Icons.Default.Settings)
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    hasMediaReadPermission: Boolean,
    hasAllFilesAccess: Boolean,
    onRequestMediaReadPermission: () -> Unit,
    onOpenAllFilesAccessSettings: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val allPhotos by viewModel.allPhotos.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalPhotoCount.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val cards by viewModel.mainCategoryCards.collectAsStateWithLifecycle()
    val selectedMain by viewModel.selectedMainCategory.collectAsStateWithLifecycle()
    val selectedSub by viewModel.selectedSubCategory.collectAsStateWithLifecycle()
    val selectedPhotos by viewModel.selectedCategoryPhotos.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val duplicatesState by viewModel.duplicatesState.collectAsStateWithLifecycle()
    val syncBatches by viewModel.syncBatches.collectAsStateWithLifecycle()
    val cloudCandidateCount by viewModel.cloudCandidateCount.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.ALBUMS) }
    var viewingPhotoId by remember { mutableStateOf<Long?>(null) }
    var showAllFilesRationale by remember { mutableStateOf(false) }

    val viewingPhoto = remember(viewingPhotoId, allPhotos) {
        viewingPhotoId?.let { id -> allPhotos.firstOrNull { it.mediaId == id } }
    }
    val hasActiveSyncHistory = remember(syncBatches) {
        syncBatches.any { !it.isReverted }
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isTablet) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTablet) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        MainTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        MainTab.ALBUMS -> AlbumsScreen(
                            isTablet = isTablet,
                            cards = cards,
                            categories = categories,
                            selectedMainCategory = selectedMain,
                            selectedSubCategory = selectedSub,
                            selectedPhotos = selectedPhotos,
                            allPhotos = allPhotos,
                            totalCount = totalCount,
                            pendingSyncCount = pendingSyncCount,
                            hasActiveSyncHistory = hasActiveSyncHistory,
                            scanProgress = scanProgress,
                            onSelectMainCategory = viewModel::selectMainCategory,
                            onSelectSubCategory = viewModel::selectSubCategory,
                            onStartScan = { guardReadThen { viewModel.startScan(forceReanalyze = false) } },
                            onSyncAll = { guardAllFilesThen { viewModel.syncToSystemAlbums(null) } },
                            onSyncCategory = { cat -> guardAllFilesThen { viewModel.syncToSystemAlbums(cat) } },
                            onUndoLatestSync = { guardAllFilesThen { viewModel.undoSync(null) } },
                            onOpenPhoto = { photo -> viewingPhotoId = photo.mediaId }
                        )

                        MainTab.SEARCH -> SearchScreen(
                            isTablet = isTablet,
                            query = searchQuery,
                            results = searchResults,
                            totalIndexedCount = totalCount,
                            onQueryChange = viewModel::updateSearchQuery,
                            onOpenPhoto = { photo -> viewingPhotoId = photo.mediaId }
                        )

                        MainTab.CLEANUP -> CleanupScreen(
                            duplicatesState = duplicatesState,
                            onDeleteSelected = { ids ->
                                guardAllFilesThen { viewModel.deletePhotosByIds(ids) }
                            }
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            categories = categories,
                            syncBatches = syncBatches,
                            cloudCandidateCount = cloudCandidateCount,
                            hasMediaReadPermission = hasMediaReadPermission,
                            hasAllFilesAccess = hasAllFilesAccess,
                            isScanning = scanProgress.isScanning,
                            onRequestReadPermission = onRequestMediaReadPermission,
                            onRequestAllFilesAccess = { showAllFilesRationale = true },
                            onSetScanRoot = viewModel::setScanRoot,
                            onAddCustomScanDir = viewModel::addCustomScanDir,
                            onRemoveCustomScanDir = viewModel::removeCustomScanDir,
                            onSetSkipHidden = viewModel::setSkipHiddenAndCache,
                            onSetAutoBackgroundScan = viewModel::setAutoBackgroundScanEnabled,
                            onSetPrivacyShield = viewModel::setPrivacyShieldEnabled,
                            onUpdateCloudConfig = viewModel::updateCloudConfig,
                            onRunCloudFallback = viewModel::runCloudFallback,
                            onForceFullScan = { guardReadThen { viewModel.startScan(forceReanalyze = true) } },
                            onReclassifyLocally = viewModel::reclassifyLocally,
                            onUpdateCategoryRule = viewModel::updateCategoryRule,
                            onAddSubCategory = viewModel::addSubCategory,
                            onDeleteCustomCategory = viewModel::deleteCustomCategory,
                            onUndoBatch = { batchId -> guardAllFilesThen { viewModel.undoSync(batchId) } }
                        )
                    }
                }
            }
        }

        if (viewingPhoto != null) {
            PhotoViewerDialog(
                photo = viewingPhoto,
                categories = categories,
                isTablet = isTablet,
                onDismiss = { viewingPhotoId = null },
                onReassignCategory = { newMain, newSub ->
                    viewModel.reassignPhotoCategory(viewingPhoto, newMain, newSub)
                },
                onTogglePrivacy = { viewModel.togglePhotoPrivacy(viewingPhoto) },
                onCopiedText = { msg -> viewModel.showMessage(msg) }
            )
        }
    }

    if (showAllFilesRationale) {
        AlertDialog(
            onDismissRequest = { showAllFilesRationale = false },
            title = { Text("需要开启「所有文件访问权限」") },
            text = {
                Text(
                    "为将确认后的照片整理到系统相册（Pictures/拾光分类/<一级大类>/）、支持一键撤销同步或安全清理重复照片，Android 系统需要你授予「拾光分类」所有文件访问权限。\n\n仅扫描与虚拟预览不需要此权限。"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showAllFilesRationale = false
                    onOpenAllFilesAccessSettings()
                }) {
                    Text("前往系统设置开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAllFilesRationale = false }) { Text("暂不开启") }
            }
        )
    }
}
