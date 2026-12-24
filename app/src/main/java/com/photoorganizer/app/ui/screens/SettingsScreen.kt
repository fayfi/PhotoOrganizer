package com.photoorganizer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photoorganizer.app.BuildConfig
import com.photoorganizer.app.data.db.SyncBatchSummary
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.ui.UpdateCheckUiState
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.AppThemeMode
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    layoutTier: WindowLayoutTier,
    settings: AppSettings,
    distinctCategoryCount: Int,
    syncBatches: List<SyncBatchSummary>,
    cloudCandidateCount: Int,
    hasMediaReadPermission: Boolean,
    hasAllFilesAccess: Boolean,
    isScanning: Boolean,
    updateCheckState: UpdateCheckUiState,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onOpenAiEngine: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onRequestReadPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSetScanRoot: (String, Boolean) -> Unit,
    onAddCustomScanDir: (String) -> Unit,
    onRemoveCustomScanDir: (String) -> Unit,
    onSetSkipHidden: (Boolean) -> Unit,
    onSetAutoBackgroundScan: (Boolean) -> Unit,
    onRunCloudFallback: () -> Unit,
    onForceFullScan: () -> Unit,
    onUndoBatch: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onOpenUpdateDownloadUrl: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    var showScanScopeSheet by remember { mutableStateOf(false) }
    var showSyncHistorySheet by remember { mutableStateOf(false) }

    val aiReady = settings.cloudConfig.isReady
    val allPermissionsGranted = hasMediaReadPermission && hasAllFilesAccess
    val enabledFoldersSummary = remember(
        settings.scanDcim,
        settings.scanPictures,
        settings.scanMiShare,
        settings.customScanDirs,
        settings.autoBackgroundScanEnabled
    ) {
        val dirs = buildList {
            if (settings.scanDcim) add("DCIM")
            if (settings.scanPictures) add("Pictures")
            if (settings.scanMiShare) add("MiShare")
            if (settings.customScanDirs.isNotEmpty()) add("+${settings.customScanDirs.size} 个目录")
        }
        val dirText = if (dirs.isEmpty()) "未选择文件夹" else dirs.joinToString("、")
        val autoText = if (settings.autoBackgroundScanEnabled) "自动整理已开启" else "手动触发整理"
        "$dirText · $autoText"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 14.dp,
                bottom = if (layoutTier.isTabletLandscape) 28.dp else 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .let { if (layoutTier.isTabletLandscape) it.widthIn(max = 760.dp) else it }
        ) {
            item {
                Text("设置", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
            }

            // 1. 外观主题 (Exact v1.2.0 3-theme color-swatch preview cards)
            item {
                SettingsSectionCard(title = "外观主题") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Surface(
                                color = if (selected) colors.accentSoft else colors.softSurface.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.accent else colors.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectThemeMode(mode) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(mode.previewBgHex))
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(mode.previewAccentHex))
                                        )
                                    }
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) colors.accent else colors.ink
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. 智能识别 (Single summary row -> opens AiEngineBottomSheet; cloud refine ONLY when cloud enabled & candidates > 0)
            item {
                SettingsCardContainer {
                    SettingsNavigationRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = if (aiReady) "智能识别 · ${settings.cloudConfig.activeProviderShortName}" else "智能识别 · 当前本地离线",
                        subtitle = if (aiReady) {
                            "${settings.cloudConfig.model} · ${if (settings.privacyShieldEnabled) "敏感内容不上云" else "未开启敏感保护"}"
                        } else {
                            if (settings.privacyShieldEnabled) "本地免费识别 · 敏感内容不上云" else "本地免费识别 · 可按需开启云端增强"
                        },
                        statusDotColor = if (aiReady) colors.success else null,
                        onClick = onOpenAiEngine
                    )

                    if (aiReady && cloudCandidateCount > 0) {
                        HorizontalDivider(color = colors.border.copy(alpha = 0.65f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "有 $cloudCandidateCount 张照片可用云端进一步识别",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            OutlinedButton(
                                onClick = onRunCloudFallback,
                                enabled = !isScanning,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("云端精修 ($cloudCandidateCount)", style = MaterialTheme.typography.labelMedium, color = colors.accent)
                            }
                        }
                    }
                }
            }

            // 3. 分类管理 (Single-line entry opening unified ManageCategoriesBottomSheet)
            item {
                SettingsCardContainer {
                    SettingsNavigationRow(
                        icon = Icons.Outlined.Tune,
                        title = "分类管理与预设模板",
                        subtitle = "共 $distinctCategoryCount 个分类 · 启停、新建或切换预设模板",
                        onClick = onOpenManageCategories
                    )
                }
            }

            // 4. 扫描与同步 (3 clean rows: Scan Folders sheet, quiet Permission status, Sync History sheet)
            item {
                SettingsCardContainer {
                    SettingsNavigationRow(
                        icon = Icons.Outlined.FolderCopy,
                        title = "扫描文件夹与自动整理",
                        subtitle = enabledFoldersSummary,
                        onClick = { showScanScopeSheet = true }
                    )

                    HorizontalDivider(color = colors.border.copy(alpha = 0.65f))

                    if (allPermissionsGranted) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Outlined.VerifiedUser,
                                containerColor = colors.successSoft,
                                iconTint = colors.success
                            )
                            Text(
                                text = "存储与相册权限",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.success,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "已全部授权",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.success,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(icon = Icons.Outlined.VerifiedUser)
                                Text(
                                    text = "存储与相册权限",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.ink
                                )
                            }
                            if (!hasMediaReadPermission) {
                                PermissionRow(
                                    title = "相册读取权限（扫描预览必需）",
                                    granted = false,
                                    actionLabel = "去授权",
                                    onClick = onRequestReadPermission
                                )
                            }
                            if (!hasAllFilesAccess) {
                                PermissionRow(
                                    title = "所有文件访问权限（写入系统相册与清理必需）",
                                    granted = false,
                                    actionLabel = "去开启",
                                    onClick = onRequestAllFilesAccess
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.65f))

                    val activeBatchCount = remember(syncBatches) { syncBatches.count { !it.isReverted } }
                    SettingsNavigationRow(
                        icon = Icons.Outlined.History,
                        title = "同步记录与还原",
                        subtitle = when {
                            syncBatches.isEmpty() -> "暂无同步记录"
                            activeBatchCount > 0 -> "有 $activeBatchCount 次同步可一键还原"
                            else -> "共 ${syncBatches.size} 条历史记录"
                        },
                        onClick = { showSyncHistorySheet = true }
                    )
                }
            }

            // 5. 关于与更新 (Single clean card, no duplicate version, no GitHub/APK jargon)
            item {
                val isChecking = updateCheckState is UpdateCheckUiState.Checking
                val statusSubtitle = when (updateCheckState) {
                    UpdateCheckUiState.Idle -> "检查是否有新版本可用"
                    UpdateCheckUiState.Checking -> "正在检查是否有新版本..."
                    is UpdateCheckUiState.UpToDate -> "已是最新版本"
                    is UpdateCheckUiState.UpdateAvailable -> "发现新版本 ${updateCheckState.release.tagName}"
                    is UpdateCheckUiState.Error -> updateCheckState.message
                }
                SettingsCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(icon = Icons.Outlined.SystemUpdate)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "拾光分类 v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink
                            )
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = when (updateCheckState) {
                                    is UpdateCheckUiState.UpToDate -> colors.success
                                    is UpdateCheckUiState.Error -> colors.danger
                                    is UpdateCheckUiState.UpdateAvailable -> colors.accent
                                    else -> colors.muted
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = !isChecking,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.border),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("检查中", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                            } else {
                                Text("检查更新", style = MaterialTheme.typography.labelMedium, color = colors.ink)
                            }
                        }
                    }
                }
            }
        }
    }

    // Secondary Drawer 1: 扫描文件夹与自动整理
    if (showScanScopeSheet) {
        ScanScopeBottomSheet(
            settings = settings,
            isScanning = isScanning,
            constrainWidth = layoutTier.isTabletOrLarger,
            onDismiss = { showScanScopeSheet = false },
            onSetScanRoot = onSetScanRoot,
            onAddCustomScanDir = onAddCustomScanDir,
            onRemoveCustomScanDir = onRemoveCustomScanDir,
            onSetSkipHidden = onSetSkipHidden,
            onSetAutoBackgroundScan = onSetAutoBackgroundScan,
            onForceFullScan = {
                showScanScopeSheet = false
                onForceFullScan()
            }
        )
    }

    // Secondary Drawer 2: 同步记录与还原
    if (showSyncHistorySheet) {
        SyncHistoryBottomSheet(
            syncBatches = syncBatches,
            constrainWidth = layoutTier.isTabletOrLarger,
            onDismiss = { showSyncHistorySheet = false },
            onUndoBatch = onUndoBatch
        )
    }

    // In-App Update Available Dialog
    val availableUpdate = updateCheckState as? UpdateCheckUiState.UpdateAvailable
    if (availableUpdate != null) {
        val release = availableUpdate.release
        AlertDialog(
            onDismissRequest = onDismissUpdateDialog,
            containerColor = colors.card,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("发现新版本 ${release.tagName}", color = colors.ink)
                    Text(
                        text = "当前版本 v${availableUpdate.currentVersion} → ${release.tagName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (release.releaseName.isNotBlank() && release.releaseName != release.tagName) {
                        Text(
                            text = release.releaseName,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink
                        )
                    }
                    Surface(
                        color = colors.softSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = release.changelog.ifBlank { "包含功能优化与体验改进，欢迎下载安装最新版本。" },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onOpenUpdateDownloadUrl(release.downloadUrl)
                        onDismissUpdateDialog()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("前往下载更新")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdateDialog) {
                    Text("稍后再说", color = colors.muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScanScopeBottomSheet(
    settings: AppSettings,
    isScanning: Boolean,
    constrainWidth: Boolean,
    onDismiss: () -> Unit,
    onSetScanRoot: (String, Boolean) -> Unit,
    onAddCustomScanDir: (String) -> Unit,
    onRemoveCustomScanDir: (String) -> Unit,
    onSetSkipHidden: (Boolean) -> Unit,
    onSetAutoBackgroundScan: (Boolean) -> Unit,
    onForceFullScan: () -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customDirInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = if (constrainWidth) 480.dp else BottomSheetDefaults.SheetMaxWidth,
        containerColor = colors.card,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (constrainWidth) it.widthIn(max = 480.dp) else it }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "扫描文件夹与自动整理",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink
            )

            Surface(
                color = colors.softSurface.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SwitchRow("相机与截屏 (DCIM)", settings.scanDcim) { onSetScanRoot("DCIM", it) }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    SwitchRow("社交与修图保存 (Pictures)", settings.scanPictures) { onSetScanRoot("Pictures", it) }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    SwitchRow("小米互传 (MiShare)", settings.scanMiShare) { onSetScanRoot("Download/MiShare", it) }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
                    SwitchRow("自动跳过隐藏与缓存目录", settings.skipHiddenAndCache) { onSetSkipHidden(it) }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customDirInput,
                    onValueChange = { customDirInput = it },
                    label = { Text("添加其他文件夹（如 Download/WeChat）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedLabelColor = colors.accent,
                        unfocusedLabelColor = colors.muted,
                        focusedTextColor = colors.ink,
                        unfocusedTextColor = colors.ink,
                        cursorColor = colors.accent
                    ),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        if (customDirInput.isNotBlank()) {
                            onAddCustomScanDir(customDirInput)
                            customDirInput = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text("添加", color = colors.ink)
                }
            }

            if (settings.customScanDirs.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings.customScanDirs.forEach { dir ->
                        InputChip(
                            selected = true,
                            onClick = { onRemoveCustomScanDir(dir) },
                            label = { Text(dir) },
                            trailingIcon = {
                                Icon(Icons.Outlined.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }

            Surface(
                color = colors.softSurface.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    SwitchRow(
                        label = "充电且连 Wi-Fi 时自动整理新照片",
                        checked = settings.autoBackgroundScanEnabled,
                        onCheckedChange = onSetAutoBackgroundScan
                    )
                }
            }

            OutlinedButton(
                onClick = onForceFullScan,
                enabled = !isScanning,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("重新扫描全部照片", color = colors.ink)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncHistoryBottomSheet(
    syncBatches: List<SyncBatchSummary>,
    constrainWidth: Boolean,
    onDismiss: () -> Unit,
    onUndoBatch: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = if (constrainWidth) 480.dp else BottomSheetDefaults.SheetMaxWidth,
        containerColor = colors.card,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (constrainWidth) it.widthIn(max = 480.dp) else it }
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "同步记录与还原",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink
            )

            if (syncBatches.isEmpty()) {
                Surface(
                    color = colors.softSurface.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "暂无同步记录。将整理好的照片写入系统相册后，可在此随时一键还原。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    syncBatches.forEach { batch ->
                        Surface(
                            color = colors.softSurface.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${fmt.format(Date(batch.timestampMs))} · 整理 ${batch.itemCount} 张",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.ink
                                    )
                                    Text(
                                        text = if (batch.isReverted) "已还原至原文件夹" else "可随时一键还原到原文件夹",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                                if (!batch.isReverted) {
                                    OutlinedButton(
                                        onClick = { onUndoBatch(batch.batchId) },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, colors.border),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Outlined.Undo, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("还原", style = MaterialTheme.typography.labelMedium, color = colors.ink)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            content()
        }
    }
}

@Composable
private fun SettingsCardContainer(
    content: @Composable () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    containerColor: Color = EditorialTheme.colors.accentSoft,
    iconTint: Color = EditorialTheme.colors.accent
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusDotColor: Color? = null,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (statusDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = EditorialTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = EditorialTheme.switchColors()
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = colors.ink)
            Text(
                text = if (granted) "已授权" else "未授权",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) colors.success else colors.danger
            )
        }
        if (!granted) {
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.accent),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall, color = colors.accent)
            }
        }
    }
}
