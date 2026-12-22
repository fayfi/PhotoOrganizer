package com.photoorganizer.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.domain.triage.TriageEngine
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoViewerDialog(
    photo: PhotoEntity,
    categories: List<CategoryDefinitionEntity>,
    albumSubTags: List<String>,
    layoutTier: WindowLayoutTier,
    onDismiss: () -> Unit,
    onReassignCategory: (String, String) -> Unit,
    onUpdateSubTag: (String) -> Unit,
    onRequestCreateCategory: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onCopiedText: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    val clipboard = LocalClipboardManager.current
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showSubTagDialog by remember { mutableStateOf(false) }
    val isLandscapeSplit = layoutTier.isTabletLandscape
    val isTabletOrLarger = layoutTier.isTabletOrLarger

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTabletOrLarger) 24.dp else 0.dp),
            shape = RoundedCornerShape(if (isTabletOrLarger) 22.dp else 0.dp),
            color = colors.card
        ) {
            if (isLandscapeSplit) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .fillMaxHeight()
                            .background(Color(0xFF101114)),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotoImageContent(photo = photo, modifier = Modifier.fillMaxSize())
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(14.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = Color.White)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhotoInfoPanelContent(
                            photo = photo,
                            onEditCategory = { showCategoryPicker = true },
                            onEditSubTag = { showSubTagDialog = true },
                            onTogglePrivacy = onTogglePrivacy,
                            onCopyOcr = {
                                clipboard.setText(AnnotatedString(photo.ocrText))
                                onCopiedText("已复制识别文字")
                            }
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFF101114)),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotoImageContent(photo = photo, modifier = Modifier.fillMaxSize())
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(12.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = Color.White)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.1f)
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhotoInfoPanelContent(
                            photo = photo,
                            onEditCategory = { showCategoryPicker = true },
                            onEditSubTag = { showSubTagDialog = true },
                            onTogglePrivacy = onTogglePrivacy,
                            onCopyOcr = {
                                clipboard.setText(AnnotatedString(photo.ocrText))
                                onCopiedText("已复制识别文字")
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCategoryPicker) {
        QuickCategoryPickerBottomSheet(
            title = "重新指定分类",
            currentMain = photo.mainCategory,
            currentSub = photo.subCategory,
            categories = categories,
            constrainWidth = isTabletOrLarger,
            onDismiss = { showCategoryPicker = false },
            onSelect = { main, sub ->
                showCategoryPicker = false
                onReassignCategory(main, sub)
            },
            onRequestCreateCategory = {
                showCategoryPicker = false
                onRequestCreateCategory()
            }
        )
    }

    if (showSubTagDialog) {
        var tagDraft by remember(photo.mediaId, photo.subCategory) {
            mutableStateOf(photo.subCategory.takeIf { it != photo.mainCategory }.orEmpty())
        }
        val suggestions = remember(albumSubTags, photo.mainCategory) {
            albumSubTags.filter { it.isNotBlank() && it != photo.mainCategory }.distinct().take(10)
        }
        AlertDialog(
            onDismissRequest = { showSubTagDialog = false },
            containerColor = colors.card,
            title = { Text("编辑子标签", color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "建议使用 2~4 个中文字（如：猫咪特写、抚仙湖路线、客厅配色），保存后将立即同步至相册顶部筛选标签。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                    OutlinedTextField(
                        value = tagDraft,
                        onValueChange = { tagDraft = it.take(10) },
                        label = { Text("子标签名称") },
                        placeholder = { Text("输入自定义子标签或点击下方已有标签") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = "本相册已有子标签（点击快速复用）",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.forEach { tag ->
                                val selected = tagDraft.trim() == tag
                                EditorialTagPill(
                                    text = tag,
                                    highlighted = selected,
                                    onClick = { tagDraft = tag }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSubTag(tagDraft)
                        showSubTagDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("保存标签")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubTagDialog = false }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }
}

@Composable
private fun PhotoImageContent(photo: PhotoEntity, modifier: Modifier = Modifier) {
    val model: Any = remember(photo.filePath, photo.contentUri) {
        val file = File(photo.filePath)
        if (file.exists()) file else photo.contentUri
    }
    AsyncImage(
        model = model,
        contentDescription = photo.fileName,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoInfoPanelContent(
    photo: PhotoEntity,
    onEditCategory: () -> Unit,
    onEditSubTag: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onCopyOcr: () -> Unit
) {
    val colors = EditorialTheme.colors
    val sourceLabel = TriageEngine.sourceBadgeLabel(photo.classificationSource)
    val confPct = (photo.confidence * 100).toInt()
    val hasDistinctSubTag = photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory

    Text(
        text = photo.fileName,
        style = MaterialTheme.typography.titleMedium,
        color = colors.ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EditorialTagPill(text = photo.mainCategory, highlighted = true, onClick = onEditCategory)
        EditorialTagPill(
            text = if (hasDistinctSubTag) "#${photo.subCategory} ✎" else "+ 添加子标签",
            highlighted = false,
            onClick = onEditSubTag
        )
        EditorialTagPill(text = "$sourceLabel · $confPct%", highlighted = false)
        EditorialTagPill(
            text = if (photo.syncStatus == SyncStatus.SYNCED) "已同步系统相册" else "虚拟预览",
            highlighted = false
        )
    }

    Text(
        text = "归类依据：${TriageEngine.conciseReason(photo)}",
        style = MaterialTheme.typography.bodySmall,
        color = colors.muted
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onEditCategory,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("改分类")
        }
        OutlinedButton(
            onClick = onEditSubTag,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.Label, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("子标签", color = colors.ink)
        }
        OutlinedButton(
            onClick = onTogglePrivacy,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (photo.isPrivateLocalOnly) colors.accent else colors.border),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                if (photo.isPrivateLocalOnly) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription = null,
                tint = if (photo.isPrivateLocalOnly) colors.accent else colors.ink,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (photo.isPrivateLocalOnly) "已锁定" else "隐私盾",
                color = if (photo.isPrivateLocalOnly) colors.accent else colors.ink,
                maxLines = 1
            )
        }
    }

    if (photo.isPrivateLocalOnly) {
        Surface(
            color = colors.accentSoft,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "隐私保护盾生效中：${photo.privacyReason ?: "仅本地处理"}，绝不上传至任何云端模型。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    HorizontalDivider(color = colors.border)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("端侧识别文字 (OCR)", style = MaterialTheme.typography.titleSmall, color = colors.ink)
        if (photo.ocrText.isNotBlank()) {
            OutlinedButton(
                onClick = onCopyOcr,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.border)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = colors.ink)
                Spacer(Modifier.width(4.dp))
                Text("复制文字", color = colors.ink)
            }
        }
    }

    Surface(
        color = colors.softSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (photo.ocrText.isBlank()) {
            Text(
                text = "未识别到明显文字内容",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            SelectionContainer {
                Text(
                    text = photo.ocrText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }

    if (photo.imageLabels.isNotBlank()) {
        Text(
            text = "视觉标签：${photo.imageLabels}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted
        )
    }

    val sizeMb = String.format("%.2f MB", photo.fileSize / (1024.0 * 1024.0))
    val metaLines = buildList {
        if (!photo.sourceAppLabel.isNullOrBlank()) add("来源应用：${photo.sourceAppLabel}")
        add("尺寸与大小：${photo.width}×${photo.height} · $sizeMb")
        add("路径：${photo.filePath}")
    }
    Text(
        text = metaLines.joinToString("\n"),
        style = MaterialTheme.typography.bodySmall,
        color = colors.muted
    )
}

@Composable
private fun EditorialTagPill(
    text: String,
    highlighted: Boolean,
    onClick: (() -> Unit)? = null
) {
    val colors = EditorialTheme.colors
    Surface(
        color = if (highlighted) colors.accentSoft else colors.softSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (highlighted) colors.accent.copy(alpha = 0.35f) else colors.border),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) colors.accent else colors.ink,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
