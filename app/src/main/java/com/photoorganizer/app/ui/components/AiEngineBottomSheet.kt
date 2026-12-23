package com.photoorganizer.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.cloud.CloudConfigValidator
import com.photoorganizer.app.domain.cloud.CloudProviderPreset
import com.photoorganizer.app.domain.cloud.CloudStrategyMode
import com.photoorganizer.app.ui.ConnectionTestUiState
import com.photoorganizer.app.ui.theme.EditorialTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiEngineBottomSheet(
    currentConfig: CloudConfig,
    privacyShieldEnabled: Boolean,
    connectionTestState: ConnectionTestUiState,
    hintBanner: String? = null,
    constrainWidth: Boolean = false,
    onDismiss: () -> Unit,
    onPrivacyShieldChange: (Boolean) -> Unit,
    onResetTestState: () -> Unit = {},
    onSaveConfig: (CloudConfig) -> Unit,
    onTestAndEnable: (CloudConfig) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPresetId by remember(currentConfig.presetId) { mutableStateOf(currentConfig.presetId) }
    var baseUrl by remember(currentConfig.baseUrl) { mutableStateOf(currentConfig.baseUrl) }
    var model by remember(currentConfig.model) { mutableStateOf(currentConfig.model) }
    var apiKey by remember(currentConfig.apiKey) { mutableStateOf(currentConfig.apiKey) }
    var cloudEnhancementEnabled by remember(currentConfig.isReady) { mutableStateOf(currentConfig.isReady) }
    var hasVerifiedCurrentDraft by remember(currentConfig.isReady, currentConfig.apiKey, currentConfig.baseUrl, currentConfig.model) {
        mutableStateOf(currentConfig.isReady)
    }
    var showApiKey by remember { mutableStateOf(false) }
    var showAdvancedFields by remember(currentConfig.presetId) {
        mutableStateOf(currentConfig.presetId == CloudProviderPreset.CUSTOM.id)
    }

    val isCustomPreset = selectedPresetId == CloudProviderPreset.CUSTOM.id
    val selectedPreset = remember(selectedPresetId) { CloudProviderPreset.fromId(selectedPresetId) }

    val keyMismatchWarning = remember(selectedPresetId, apiKey) {
        CloudConfigValidator.detectKeyPresetMismatch(selectedPresetId, apiKey)
    }
    val textOnlyModelWarning = remember(model) {
        CloudConfigValidator.detectTextOnlyModel(model)
    }

    // Sync toggle ON automatically when live multimodal test succeeds
    LaunchedEffect(connectionTestState) {
        if (connectionTestState is ConnectionTestUiState.Completed && connectionTestState.result.success) {
            hasVerifiedCurrentDraft = true
            cloudEnhancementEnabled = true
        }
    }

    // If user edits model into a known text-only model, immediately block enabling
    LaunchedEffect(textOnlyModelWarning) {
        if (textOnlyModelWarning != null) {
            cloudEnhancementEnabled = false
            hasVerifiedCurrentDraft = false
        }
    }

    val canToggleEnable = (hasVerifiedCurrentDraft || currentConfig.isConfigured) &&
        apiKey.isNotBlank() &&
        baseUrl.isNotBlank() &&
        model.isNotBlank() &&
        textOnlyModelWarning == null

    fun buildDraftConfig(forceEnabled: Boolean = cloudEnhancementEnabled): CloudConfig {
        val effectiveEnabled = forceEnabled &&
            apiKey.isNotBlank() &&
            baseUrl.isNotBlank() &&
            model.isNotBlank() &&
            textOnlyModelWarning == null
        return currentConfig.copy(
            enabled = effectiveEnabled,
            strategyMode = if (effectiveEnabled) {
                CloudStrategyMode.CONTACT_SHEET_FALLBACK
            } else {
                CloudStrategyMode.OFFLINE_ONLY
            },
            presetId = selectedPresetId,
            baseUrl = baseUrl.trim(),
            apiKey = apiKey.trim(),
            model = model.trim()
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.muted,
        focusedTextColor = colors.ink,
        unfocusedTextColor = colors.ink,
        cursorColor = colors.accent
    )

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
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "视觉模型配置（支持看图）",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink
                )
                Text(
                    text = "采用 4×4 拼图批量识图，仅对本地难判断照片请求云端",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }

            if (!hintBanner.isNullOrBlank()) {
                Surface(
                    color = colors.accentSoft,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = hintBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Provider preset chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "选择视觉模型服务商",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CloudProviderPreset.entries.forEach { preset ->
                        val selected = selectedPresetId == preset.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selectedPresetId != preset.id) {
                                    selectedPresetId = preset.id
                                    if (preset == CloudProviderPreset.CUSTOM) {
                                        baseUrl = ""
                                        model = ""
                                        showAdvancedFields = true
                                    } else {
                                        baseUrl = preset.defaultBaseUrl
                                        model = preset.defaultModel
                                        showAdvancedFields = false
                                    }
                                    hasVerifiedCurrentDraft = false
                                    cloudEnhancementEnabled = false
                                    onResetTestState()
                                }
                            },
                            label = {
                                Text(
                                    text = preset.shortName,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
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
            }

            // Explicit Vision-Only Guidance right above API Key input
            Surface(
                color = colors.softSurface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = "需使用支持看图的多模态视觉模型（如通义千问 VL、豆包视觉、智谱 GLM-4V、Gemini），DeepSeek 官方纯文本模型暂不支持。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink
                    )
                }
            }

            // API Key input + live key-prefix mismatch warning
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        hasVerifiedCurrentDraft = false
                        onResetTestState()
                    },
                    label = { Text("API Key（仅保存在本机）") },
                    placeholder = {
                        Text(
                            text = if (selectedPreset == CloudProviderPreset.GEMINI) "AIza..." else "sk-...",
                            color = colors.muted
                        )
                    },
                    singleLine = true,
                    isError = keyMismatchWarning != null,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "隐藏密钥" else "显示密钥",
                                tint = colors.muted
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (keyMismatchWarning != null) {
                    InlineWarningBanner(text = keyMismatchWarning)
                }
            }

            // Preset compact summary with optional "高级修改" expand toggle vs Custom expanded fields
            if (!isCustomPreset) {
                Surface(
                    color = colors.softSurface.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvancedFields = !showAdvancedFields }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "默认接口：${selectedPreset.shortName} · ${model.ifBlank { selectedPreset.defaultModel }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (showAdvancedFields) "收起" else "高级修改",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent
                            )
                            Icon(
                                imageVector = if (showAdvancedFields) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (isCustomPreset || showAdvancedFields) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            hasVerifiedCurrentDraft = false
                            onResetTestState()
                        },
                        label = { Text("Base URL（OpenAI 兼容接口）") },
                        placeholder = { Text("https://your-endpoint/v1", color = colors.muted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = model,
                            onValueChange = {
                                model = it
                                hasVerifiedCurrentDraft = false
                                onResetTestState()
                            },
                            label = { Text("模型名称 (Model)") },
                            placeholder = { Text("填写支持看图的视觉模型名，如 gpt-4o-mini", color = colors.muted) },
                            singleLine = true,
                            isError = textOnlyModelWarning != null,
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (textOnlyModelWarning != null) {
                            InlineWarningBanner(text = textOnlyModelWarning)
                        }
                    }
                }
            } else if (textOnlyModelWarning != null) {
                InlineWarningBanner(text = textOnlyModelWarning)
            }

            // Single clean boolean toggle replacing the 3-way strategy cards
            Surface(
                color = colors.softSurface.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (cloudEnhancementEnabled) colors.accent.copy(alpha = 0.4f) else colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = if (cloudEnhancementEnabled) colors.accent else colors.muted,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "启用云端 AI 增强",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink
                        )
                        Text(
                            text = "仅对本地难以判断的照片压缩拼图后请求云端，兼顾准确度与极低费用。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Switch(
                        checked = cloudEnhancementEnabled,
                        enabled = cloudEnhancementEnabled || canToggleEnable,
                        onCheckedChange = { nextEnabled ->
                            if (!nextEnabled) {
                                cloudEnhancementEnabled = false
                                onSaveConfig(buildDraftConfig(forceEnabled = false))
                            } else if (canToggleEnable) {
                                cloudEnhancementEnabled = true
                                onSaveConfig(buildDraftConfig(forceEnabled = true))
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }
            }

            // Privacy Shield Toggle (ON by default)
            Surface(
                color = colors.softSurface.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "隐私保护盾（证件/证书/简历绝不上云）",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink
                        )
                        Text(
                            text = "身份证、证书、个人简历与银行卡强制仅本地处理",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Switch(
                        checked = privacyShieldEnabled,
                        onCheckedChange = onPrivacyShieldChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }
            }

            // Connection test status feedback
            when (connectionTestState) {
                ConnectionTestUiState.Idle -> Unit
                ConnectionTestUiState.Testing -> {
                    Surface(
                        color = colors.softSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                            Text(
                                text = "正在向 ${selectedPreset.shortName} 发送看图测试（16×16 校验图）...",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink
                            )
                        }
                    }
                }
                is ConnectionTestUiState.Completed -> {
                    val res = connectionTestState.result
                    Surface(
                        color = if (res.success) colors.successSoft else colors.dangerSoft,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (res.success) colors.success.copy(alpha = 0.35f) else colors.danger.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (res.success) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (res.success) colors.success else colors.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (res.success) colors.success else colors.danger
                            )
                        }
                    }
                }
            }

            // Action Buttons
            val canRunTest = connectionTestState !is ConnectionTestUiState.Testing &&
                apiKey.isNotBlank() &&
                baseUrl.isNotBlank() &&
                model.isNotBlank() &&
                textOnlyModelWarning == null

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSaveConfig(buildDraftConfig())
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Text("保存配置", color = colors.ink)
                }

                Button(
                    onClick = { onTestAndEnable(buildDraftConfig(forceEnabled = true)) },
                    enabled = canRunTest,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(
                        text = if (connectionTestState is ConnectionTestUiState.Testing) "校验中..." else "测试看图并启用",
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineWarningBanner(text: String) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.dangerSoft,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger
            )
        }
    }
}
