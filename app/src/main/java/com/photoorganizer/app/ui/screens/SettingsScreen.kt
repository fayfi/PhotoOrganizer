package com.photoorganizer.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.SyncBatchSummary
import com.photoorganizer.app.data.prefs.AppSettings
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.cloud.CloudProviderPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    categories: List<CategoryDefinitionEntity>,
    syncBatches: List<SyncBatchSummary>,
    cloudCandidateCount: Int,
    hasMediaReadPermission: Boolean,
    hasAllFilesAccess: Boolean,
    isScanning: Boolean,
    onRequestReadPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSetScanRoot: (String, Boolean) -> Unit,
    onAddCustomScanDir: (String) -> Unit,
    onRemoveCustomScanDir: (String) -> Unit,
    onSetSkipHidden: (Boolean) -> Unit,
    onSetAutoBackgroundScan: (Boolean) -> Unit,
    onSetPrivacyShield: (Boolean) -> Unit,
    onUpdateCloudConfig: (CloudConfig) -> Unit,
    onRunCloudFallback: () -> Unit,
    onForceFullScan: () -> Unit,
    onReclassifyLocally: () -> Unit,
    onUpdateCategoryRule: (CategoryDefinitionEntity, String, String) -> Unit,
    onAddSubCategory: (String, String, String) -> Unit,
    onDeleteCustomCategory: (CategoryDefinitionEntity) -> Unit,
    onUndoBatch: (String) -> Unit
) {
    var customDirInput by remember { mutableStateOf("") }
    var editingRule by remember { mutableStateOf<CategoryDefinitionEntity?>(null) }
    var addingToMain by remember { mutableStateOf<String?>(null) }
    var expandedMain by remember { mutableStateOf<String?>(null) }

    // Local draft for cloud config so text fields feel responsive
    var cloudBaseUrl by remember(settings.cloudConfig.baseUrl) { mutableStateOf(settings.cloudConfig.baseUrl) }
    var cloudApiKey by remember(settings.cloudConfig.apiKey) { mutableStateOf(settings.cloudConfig.apiKey) }
    var cloudModel by remember(settings.cloudConfig.model) { mutableStateOf(settings.cloudConfig.model) }
    var cloudThreshold by remember(settings.cloudConfig.confidenceThreshold) { mutableStateOf(settings.cloudConfig.confidenceThreshold) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text("设置与分类引擎", style = MaterialTheme.typography.titleLarge)
        }

        // 1. Permissions Card
        item {
            SettingsSectionCard(title = "存储与相册权限") {
                PermissionRow(
                    title = "相册读取权限（扫描预览必需）",
                    granted = hasMediaReadPermission,
                    actionLabel = "去授权",
                    onClick = onRequestReadPermission
                )
                HorizontalDivider()
                PermissionRow(
                    title = "所有文件访问权限（同步系统相册/撤销/清理重复必需）",
                    granted = hasAllFilesAccess,
                    actionLabel = "去开启",
                    onClick = onRequestAllFilesAccess
                )
            }
        }

        // 2. Scan Scope & Background Worker Card
        item {
            SettingsSectionCard(title = "扫描目录与增量任务") {
                SwitchRow("扫描 DCIM（相机与系统截屏）", settings.scanDcim) { onSetScanRoot("DCIM", it) }
                SwitchRow("扫描 Pictures（小红书/微信/修图等）", settings.scanPictures) { onSetScanRoot("Pictures", it) }
                SwitchRow("扫描 Download/MiShare（小米互传）", settings.scanMiShare) { onSetScanRoot("Download/MiShare", it) }
                SwitchRow("自动跳过隐藏/缓存/回收站目录 (.globalTrash, .thumbnails 等)", settings.skipHiddenAndCache) {
                    onSetSkipHidden(it)
                }

                // Custom directory input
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
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            if (customDirInput.isNotBlank()) {
                                onAddCustomScanDir(customDirInput)
                                customDirInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("添加")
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
                                    Icon(Icons.Default.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()
                SwitchRow(
                    label = "充电且连接 Wi-Fi 时后台自动增量扫描（仅处理新增图片）",
                    checked = settings.autoBackgroundScanEnabled,
                    onCheckedChange = onSetAutoBackgroundScan
                )
                OutlinedButton(onClick = onForceFullScan, enabled = !isScanning) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("全量重新分析全部照片")
                }
            }
        }

        // 3. Privacy Shield Card
        item {
            SettingsSectionCard(title = "隐私保护盾") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("敏感图片永不上传云端（默认开启）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "自动识别身份证、证件照、证书、简历、银行卡与个人凭证，强制标记为仅本地处理。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.privacyShieldEnabled,
                        onCheckedChange = onSetPrivacyShield
                    )
                }
            }
        }

        // 4. Editable Category & Keywords Management
        item {
            SettingsSectionCard(title = "分类体系与关键词管理（8大类 · 可自定义）") {
                Text(
                    text = "可随时新增子类或修改触发关键词，修改后点击下方按钮即可基于本地已识别的 OCR 文字瞬间重分类（0 Token）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val grouped = remember(categories) { categories.groupBy { it.mainCategory } }
                grouped.forEach { (main, subs) ->
                    val isExpanded = expandedMain == main
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { expandedMain = if (isExpanded) null else main }
                            ) {
                                Text(
                                    text = "$main (${subs.size} 个子类)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null
                                )
                            }
                            TextButton(onClick = { addingToMain = main }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("新增子类")
                            }
                        }

                        if (isExpanded) {
                            subs.forEach { rule ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rule.subCategory, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "关键词：${rule.keywordsCsv.ifBlank { "（无）" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { editingRule = rule }) {
                                        Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                                    }
                                    if (rule.isUserCustom) {
                                        IconButton(onClick = { onDeleteCustomCategory(rule) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }

                Spacer(Modifier.height(4.dp))
                Button(onClick = onReclassifyLocally, enabled = !isScanning) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("按最新规则立即本地重分类")
                }
            }
        }

        // 5. Optional Layer-3 Cloud 4x4 Contact-Sheet Fallback
        item {
            SettingsSectionCard(title = "云端 4×4 拼图兜底（可选，默认关闭）") {
                SwitchRow(
                    label = "启用云端视觉模型兜底（16张低置信度非隐私图拼为1张图，大幅省 Token）",
                    checked = settings.cloudConfig.enabled,
                    onCheckedChange = { enabled ->
                        onUpdateCloudConfig(
                            settings.cloudConfig.copy(
                                enabled = enabled,
                                baseUrl = cloudBaseUrl,
                                apiKey = cloudApiKey,
                                model = cloudModel,
                                confidenceThreshold = cloudThreshold
                            )
                        )
                    }
                )

                Text("一键填入预设服务商", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CloudProviderPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.cloudConfig.presetId == preset.id,
                            onClick = {
                                cloudBaseUrl = preset.defaultBaseUrl
                                cloudModel = preset.defaultModel
                                onUpdateCloudConfig(
                                    settings.cloudConfig.copy(
                                        presetId = preset.id,
                                        baseUrl = preset.defaultBaseUrl,
                                        model = preset.defaultModel,
                                        apiKey = cloudApiKey,
                                        confidenceThreshold = cloudThreshold
                                    )
                                )
                            },
                            label = { Text(preset.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = cloudBaseUrl,
                    onValueChange = { cloudBaseUrl = it },
                    label = { Text("OpenAI 兼容 Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cloudModel,
                    onValueChange = { cloudModel = it },
                    label = { Text("视觉模型名称 (Model)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cloudApiKey,
                    onValueChange = { cloudApiKey = it },
                    label = { Text("API Key（仅保存在本机 DataStore）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                Column {
                    Text(
                        text = "触发云端兜底的置信度阈值：${(cloudThreshold * 100).toInt()}%（低于此值的非隐私照片将进入拼图批次）",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = cloudThreshold,
                        onValueChange = { cloudThreshold = it },
                        valueRange = 0.30f..0.85f
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            onUpdateCloudConfig(
                                settings.cloudConfig.copy(
                                    baseUrl = cloudBaseUrl.trim(),
                                    apiKey = cloudApiKey.trim(),
                                    model = cloudModel.trim(),
                                    confidenceThreshold = cloudThreshold
                                )
                            )
                        }
                    ) {
                        Text("保存云端配置")
                    }
                    Button(
                        onClick = {
                            onUpdateCloudConfig(
                                settings.cloudConfig.copy(
                                    enabled = true,
                                    baseUrl = cloudBaseUrl.trim(),
                                    apiKey = cloudApiKey.trim(),
                                    model = cloudModel.trim(),
                                    confidenceThreshold = cloudThreshold
                                )
                            )
                            onRunCloudFallback()
                        },
                        enabled = !isScanning && cloudApiKey.isNotBlank()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("立即云端精修 ($cloudCandidateCount 张)")
                    }
                }
            }
        }

        // 6. Sync History & One-Click Undo
        item {
            SettingsSectionCard(title = "系统相册同步历史（支持一键撤销）") {
                if (syncBatches.isEmpty()) {
                    Text(
                        text = "暂无同步记录。你在相册分类页点击「一键同步到系统相册」后，每次移动都会记录在此并可随时一键还原。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = if (batch.isReverted) "已撤销并恢复原路径" else "批次号：${batch.batchId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!batch.isReverted) {
                                OutlinedButton(onClick = { onUndoBatch(batch.batchId) }) {
                                    Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("撤销")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // Edit existing subcategory dialog
    editingRule?.let { rule ->
        var nameDraft by remember(rule.id) { mutableStateOf(rule.subCategory) }
        var kwDraft by remember(rule.id) { mutableStateOf(rule.keywordsCsv) }
        AlertDialog(
            onDismissRequest = { editingRule = null },
            title = { Text("编辑子类规则（${rule.mainCategory}）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("子类名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it },
                        label = { Text("触发关键词（用英文或中文逗号分隔）") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateCategoryRule(rule, nameDraft, kwDraft)
                    editingRule = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingRule = null }) { Text("取消") }
            }
        )
    }

    // Add new subcategory dialog
    addingToMain?.let { main ->
        var subName by remember(main) { mutableStateOf("") }
        var kwDraft by remember(main) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingToMain = null },
            title = { Text("在「$main」下新增子类") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        label = { Text("新子类名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it },
                        label = { Text("触发关键词（逗号分隔）") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = subName.isNotBlank(),
                    onClick = {
                        onAddSubCategory(main, subName, kwDraft)
                        addingToMain = null
                    }
                ) { Text("添加") }
            },
            dismissButton = {
                TextButton(onClick = { addingToMain = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (granted) "已授权" else "未授权",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        if (!granted) {
            FilledTonalButton(onClick = onClick) { Text(actionLabel) }
        }
    }
}
