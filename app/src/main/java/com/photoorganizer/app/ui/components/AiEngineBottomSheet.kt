package com.photoorganizer.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
    onSaveConfig: (CloudConfig) -> Unit,
    onTestAndEnable: (CloudConfig) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPresetId by remember(currentConfig.presetId) { mutableStateOf(currentConfig.presetId) }
    var baseUrl by remember(currentConfig.baseUrl) { mutableStateOf(currentConfig.baseUrl) }
    var model by remember(currentConfig.model) { mutableStateOf(currentConfig.model) }
    var apiKey by remember(currentConfig.apiKey) { mutableStateOf(currentConfig.apiKey) }
    var strategyMode by remember(currentConfig.strategyMode) { mutableStateOf(currentConfig.strategyMode) }
    var showApiKey by remember { mutableStateOf(false) }

    fun buildDraftConfig(): CloudConfig = currentConfig.copy(
        enabled = strategyMode != CloudStrategyMode.OFFLINE_ONLY,
        strategyMode = strategyMode,
        presetId = selectedPresetId,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim()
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AI 视觉引擎配置",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink
                )
                Text(
                    text = "支持主流多模态模型，采用 4×4 拼图批量识图以大幅降低费用",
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
                    text = "选择服务商预设",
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
                                selectedPresetId = preset.id
                                baseUrl = preset.defaultBaseUrl
                                model = preset.defaultModel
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

            // Input fields
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.border,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.muted,
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink,
                cursorColor = colors.accent
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key（仅保存在本机）") },
                placeholder = { Text("sk-...", color = colors.muted) },
                singleLine = true,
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

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("模型名称 (Model)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL（OpenAI 兼容接口）") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            // 3-column Cloud Strategy Mode selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "云端协同策略",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudStrategyMode.entries.forEach { mode ->
                        val isSelected = strategyMode == mode
                        Surface(
                            color = if (isSelected) colors.accentSoft else colors.softSurface.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.accent else colors.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { strategyMode = mode }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) colors.accent else colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.accent.copy(alpha = 0.85f) else colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Text(
                    text = strategyMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }

            // Privacy Shield Toggle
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
                            text = "隐私保护盾（证件/简历绝不上云）",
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
                                text = "正在向 ${CloudProviderPreset.fromId(selectedPresetId).shortName} 发起连通性与鉴权测试...",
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
                    onClick = { onTestAndEnable(buildDraftConfig()) },
                    enabled = connectionTestState !is ConnectionTestUiState.Testing && apiKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(
                        text = if (connectionTestState is ConnectionTestUiState.Testing) "测试中..." else "测试连接并启用",
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
