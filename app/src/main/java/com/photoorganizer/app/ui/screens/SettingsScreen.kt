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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photoorganizer.app.BuildConfig
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.SyncBatchSummary
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.domain.classifier.CategoryPresetPack
import com.photoorganizer.app.ui.UpdateCheckUiState
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.AppThemeMode
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    layoutTier: WindowLayoutTier,
    settings: AppSettings,
    categories: List<CategoryDefinitionEntity>,
    syncBatches: List<SyncBatchSummary>,
    cloudCandidateCount: Int,
    hasMediaReadPermission: Boolean,
    hasAllFilesAccess: Boolean,
    isScanning: Boolean,
    updateCheckState: UpdateCheckUiState,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onOpenAiEngine: () -> Unit,
    onApplyPresetPack: (CategoryPresetPack) -> Unit,
    onOpenCreateCategory: () -> Unit,
    onRequestReadPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSetScanRoot: (String, Boolean) -> Unit,
    onAddCustomScanDir: (String) -> Unit,
    onRemoveCustomScanDir: (String) -> Unit,
    onSetSkipHidden: (Boolean) -> Unit,
    onSetAutoBackgroundScan: (Boolean) -> Unit,
    onSetPrivacyShield: (Boolean) -> Unit,
    onRunCloudFallback: () -> Unit,
    onForceFullScan: () -> Unit,
    onReclassifyLocally: () -> Unit,
    onUpdateCategoryRule: (CategoryDefinitionEntity, String, String, String) -> Unit,
    onToggleCategoryEnabled: (CategoryDefinitionEntity, Boolean) -> Unit,
    onRenameMainCategory: (String, String) -> Unit,
    onAddSubCategory: (String, String, String, String) -> Unit,
    onDeleteCategory: (CategoryDefinitionEntity) -> Unit,
    onUndoBatch: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onOpenUpdateDownloadUrl: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    var customDirInput by remember { mutableStateOf("") }
    var editingRule by remember { mutableStateOf<CategoryDefinitionEntity?>(null) }
    var addingToMain by remember { mutableStateOf<String?>(null) }
    var renamingMain by remember { mutableStateOf<String?>(null) }
    var expandedMain by remember { mutableStateOf<String?>(null) }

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
                bottom = if (layoutTier.isTabletLandscape) 32.dp else 108.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .let { if (layoutTier.isTabletLandscape) it.widthIn(max = 760.dp) else it }
        ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("设置", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                Text(
                    text = "主题外观、AI 视觉引擎、自定义分类与隐私同步管理",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }

        // 1. Theme Selector (3 Editorial Themes)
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
                                // Swatch preview circle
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

        // 2. AI Visual Engine Summary Card (opens AiEngineBottomSheet directly)
        item {
            val aiReady = settings.cloudConfig.isReady
            SettingsSectionCard(title = "AI 视觉引擎") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (aiReady) colors.success else colors.muted.copy(alpha = 0.5f))
                        )
                        Column {
                            Text(
                                text = if (aiReady) {
                                    "${settings.cloudConfig.activeProviderShortName} · ${settings.cloudConfig.strategyMode.title}"
                                } else {
                                    "当前运行：纯离线模式（0 费用）"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink
                            )
                            Text(
                                text = if (aiReady) {
                                    "模型：${settings.cloudConfig.model}"
                                } else {
                                    "可随时接入通义千问 VL、豆包、Gemini 或智谱 GLM-4V"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAiEngine,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("配置 AI 引擎")
                    }
                    OutlinedButton(
                        onClick = onRunCloudFallback,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("云端精修 ($cloudCandidateCount)", color = colors.ink)
                    }
                }
            }
        }

        // 3. Privacy Shield
        item {
            SettingsSectionCard(title = "隐私保护盾") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.accent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("敏感图片永不上传云端（默认开启）", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                        Text(
                            text = "自动识别身份证、证件照、证书、个人简历与银行卡，强制仅在本地处理。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Switch(
                        checked = settings.privacyShieldEnabled,
                        onCheckedChange = onSetPrivacyShield,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }
            }
        }

        // 4. Dynamic Categories & Preset Packs
        item {
            SettingsSectionCard(title = "分类体系与预设包") {
                Text(
                    text = "可一键切换预设分类包、自由新建/编辑/停用/删除任意分类。自定义描述与关键词会同时参与离线打分与云端 4×4 拼图提示词。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryPresetPack.entries.forEach { pack ->
                        val selected = settings.activePresetPackId == pack.id
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyPresetPack(pack) },
                            label = { Text(pack.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.softSurface,
                                labelColor = colors.ink,
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.accent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.border,
                                selectedBorderColor = colors.accent
                            )
                        )
                    }
                }

                HorizontalDivider(color = colors.border)

                val grouped = remember(categories) { categories.groupBy { it.mainCategory } }
                grouped.forEach { (main, subs) ->
                    val isExpanded = expandedMain == main
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { expandedMain = if (isExpanded) null else main }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$main (${subs.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { renamingMain = main }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "重命名大类", tint = colors.muted, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { addingToMain = main }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Add, contentDescription = "新增子类", tint = colors.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (isExpanded) {
                            subs.forEach { rule ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rule.subCategory,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (rule.isEnabled) colors.ink else colors.muted
                                        )
                                        val subMeta = rule.description.ifBlank { rule.keywordsCsv.ifBlank { "（无关键词）" } }
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { editingRule = rule }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = colors.muted, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(onClick = { onDeleteCategory(rule) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = colors.danger, modifier = Modifier.size(17.dp))
                                    }
                                    Switch(
                                        checked = rule.isEnabled,
                                        onCheckedChange = { onToggleCategoryEnabled(rule, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.onAccent,
                                            checkedTrackColor = colors.accent
                                        )
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCreateCategory,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新建分类", color = colors.ink)
                    }
                    Button(
                        onClick = onReclassifyLocally,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("立即本地重匹配")
                    }
                }
            }
        }

        // 5. Permissions
        item {
            SettingsSectionCard(title = "存储与相册权限") {
                PermissionRow(
                    title = "相册读取权限（扫描预览必需）",
                    granted = hasMediaReadPermission,
                    actionLabel = "去授权",
                    onClick = onRequestReadPermission
                )
                HorizontalDivider(color = colors.border)
                PermissionRow(
                    title = "所有文件访问权限（同步系统相册 / 撤销 / 清理重复必需）",
                    granted = hasAllFilesAccess,
                    actionLabel = "去开启",
                    onClick = onRequestAllFilesAccess
                )
            }
        }

        // 6. Scan Scope & Background Worker
        item {
            SettingsSectionCard(title = "扫描目录与后台任务") {
                SwitchRow("扫描 DCIM（相机与系统截屏）", settings.scanDcim) { onSetScanRoot("DCIM", it) }
                SwitchRow("扫描 Pictures（小红书/微信/修图等）", settings.scanPictures) { onSetScanRoot("Pictures", it) }
                SwitchRow("扫描 Download/MiShare（小米互传）", settings.scanMiShare) { onSetScanRoot("Download/MiShare", it) }
                SwitchRow("自动跳过隐藏/缓存/回收站目录", settings.skipHiddenAndCache) {
                    onSetSkipHidden(it)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customDirInput,
                        onValueChange = { customDirInput = it },
                        label = { Text("自定义相对目录（如 Download/WeChat）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink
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

                HorizontalDivider(color = colors.border)
                SwitchRow(
                    label = "充电且连接 Wi-Fi 时后台自动增量扫描",
                    checked = settings.autoBackgroundScanEnabled,
                    onCheckedChange = onSetAutoBackgroundScan
                )
                OutlinedButton(
                    onClick = onForceFullScan,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("全量重新分析全部照片", color = colors.ink)
                }
            }
        }

        // 7. Sync History & One-Click Undo
        item {
            SettingsSectionCard(title = "系统相册同步历史（一键撤销）") {
                if (syncBatches.isEmpty()) {
                    Text(
                        text = "暂无同步记录。在相册页点击「同步系统相册」后，每次移动都会记录在此并支持随时一键还原。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }
                    syncBatches.forEach { batch ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${fmt.format(Date(batch.timestampMs))} · 移动 ${batch.itemCount} 张",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink
                                )
                                Text(
                                    text = if (batch.isReverted) "已撤销并恢复原路径" else "批次号：${batch.batchId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted
                                )
                            }
                            if (!batch.isReverted) {
                                OutlinedButton(
                                    onClick = { onUndoBatch(batch.batchId) },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, colors.border)
                                ) {
                                    Icon(Icons.Outlined.Undo, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("撤销", color = colors.ink)
                                }
                            }
                        }
                        HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    }
                }
            }
        }

        // 8. App Version & In-App GitHub Update Checker
        item {
            SettingsSectionCard(title = "检查更新") {
                val isChecking = updateCheckState is UpdateCheckUiState.Checking
                val statusSubtitle = when (updateCheckState) {
                    UpdateCheckUiState.Idle -> "当前版本 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 检查新版 APK"
                    UpdateCheckUiState.Checking -> "正在连接 GitHub Releases 检查最新版本..."
                    is UpdateCheckUiState.UpToDate -> "已是最新版本（${updateCheckState.latestTag}）"
                    is UpdateCheckUiState.UpdateAvailable -> "发现新版本 ${updateCheckState.release.tagName}，可前往下载更新"
                    is UpdateCheckUiState.Error -> updateCheckState.message
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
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
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = !isChecking,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("检查中", color = colors.muted)
                        } else {
                            Text("检查更新", color = colors.ink)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        }
    }

    // In-App GitHub Update Available Dialog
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

    // Edit existing subcategory rule dialog
    editingRule?.let { rule ->
        var nameDraft by remember(rule.id) { mutableStateOf(rule.subCategory) }
        var descDraft by remember(rule.id) { mutableStateOf(rule.description) }
        var kwDraft by remember(rule.id) { mutableStateOf(rule.keywordsCsv) }
        AlertDialog(
            onDismissRequest = { editingRule = null },
            containerColor = colors.card,
            title = { Text("编辑分类规则（${rule.mainCategory}）", color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("子分类名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descDraft,
                        onValueChange = { descDraft = it },
                        label = { Text("一句话描述（同步用于 AI 提示词）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it },
                        label = { Text("触发关键词（逗号或顿号分隔）") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCategoryRule(rule, nameDraft, kwDraft, descDraft)
                        editingRule = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingRule = null }) { Text("取消", color = colors.muted) }
            }
        )
    }

    // Add new subcategory dialog
    addingToMain?.let { main ->
        var subName by remember(main) { mutableStateOf("") }
        var descDraft by remember(main) { mutableStateOf("") }
        var kwDraft by remember(main) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingToMain = null },
            containerColor = colors.card,
            title = { Text("在「$main」下新增子分类", color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        label = { Text("子分类名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descDraft,
                        onValueChange = { descDraft = it },
                        label = { Text("一句话描述") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it },
                        label = { Text("关键词（逗号或顿号分隔）") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = subName.isNotBlank(),
                    onClick = {
                        onAddSubCategory(main, subName, kwDraft, descDraft)
                        addingToMain = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("添加") }
            },
            dismissButton = {
                TextButton(onClick = { addingToMain = null }) { Text("取消", color = colors.muted) }
            }
        )
    }

    // Rename main category dialog
    renamingMain?.let { oldMain ->
        var newName by remember(oldMain) { mutableStateOf(oldMain) }
        AlertDialog(
            onDismissRequest = { renamingMain = null },
            containerColor = colors.card,
            title = { Text("重命名一级相册分类", color = colors.ink) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("新分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank() && newName.trim() != oldMain,
                    onClick = {
                        onRenameMainCategory(oldMain, newName.trim())
                        renamingMain = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renamingMain = null }) { Text("取消", color = colors.muted) }
            }
        )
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            content()
        }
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent
            )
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
            Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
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
                border = BorderStroke(1.dp, colors.accent)
            ) {
                Text(actionLabel, color = colors.accent)
            }
        }
    }
}
