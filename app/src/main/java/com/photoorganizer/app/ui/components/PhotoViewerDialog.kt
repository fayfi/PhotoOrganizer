package com.photoorganizer.app.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.domain.classifier.ClassificationSource
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoViewerDialog(
    photo: PhotoEntity,
    categories: List<CategoryDefinitionEntity>,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    onReassignCategory: (String, String) -> Unit,
    onTogglePrivacy: () -> Unit,
    onCopiedText: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showCategoryPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isTablet) 24.dp else 0.dp),
            shape = RoundedCornerShape(if (isTablet) 20.dp else 0.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            if (isTablet) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left image canvas
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .fillMaxHeight()
                            .background(Color(0xFF101012)),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotoImageContent(photo = photo, modifier = Modifier.fillMaxSize())
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭", tint = Color.White)
                        }
                    }

                    // Right info & actions panel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhotoInfoPanelContent(
                            photo = photo,
                            onEditCategory = { showCategoryPicker = true },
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
                            .background(Color(0xFF101012)),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotoImageContent(photo = photo, modifier = Modifier.fillMaxSize())
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭", tint = Color.White)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PhotoInfoPanelContent(
                            photo = photo,
                            onEditCategory = { showCategoryPicker = true },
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
        CategoryPickerDialog(
            currentMain = photo.mainCategory,
            currentSub = photo.subCategory,
            categories = categories,
            onDismiss = { showCategoryPicker = false },
            onSelect = { main, sub ->
                showCategoryPicker = false
                onReassignCategory(main, sub)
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
    onTogglePrivacy: () -> Unit,
    onCopyOcr: () -> Unit
) {
    val source = ClassificationSource.fromCode(photo.classificationSource)
    val confPct = (photo.confidence * 100).toInt()

    Text(
        text = photo.fileName,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AssistChip(onClick = onEditCategory, label = { Text(photo.mainCategory) })
        AssistChip(onClick = onEditCategory, label = { Text(photo.subCategory) })
        AssistChip(onClick = {}, label = { Text("来源: ${source.displayLabel} ($confPct%)") })
        AssistChip(
            onClick = {},
            label = { Text(if (photo.syncStatus == SyncStatus.SYNCED) "已同步系统相册" else "虚拟预览") }
        )
    }

    if (photo.classificationReason.isNotBlank()) {
        Text(
            text = "判定依据：${photo.classificationReason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(onClick = onEditCategory, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("修改分类")
        }
        FilledTonalButton(onClick = onTogglePrivacy, modifier = Modifier.weight(1f)) {
            Icon(
                if (photo.isPrivateLocalOnly) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(if (photo.isPrivateLocalOnly) "已隐私锁定" else "设为隐私保护")
        }
    }

    if (photo.isPrivateLocalOnly) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = "隐私保护盾生效中：${photo.privacyReason ?: "仅本地处理"}，绝不会上传至任何云端模型。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
    }

    HorizontalDivider()

    // OCR section
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("端侧识别文字 (OCR)", style = MaterialTheme.typography.titleSmall)
        if (photo.ocrText.isNotBlank()) {
            OutlinedButton(onClick = onCopyOcr) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("复制文字")
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (photo.ocrText.isBlank()) {
            Text(
                text = "未识别到明显文字内容",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        } else {
            SelectionContainer {
                Text(
                    text = photo.ocrText,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }

    if (photo.imageLabels.isNotBlank()) {
        Text(
            text = "视觉标签：${photo.imageLabels}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CategoryPickerDialog(
    currentMain: String,
    currentSub: String,
    categories: List<CategoryDefinitionEntity>,
    onDismiss: () -> Unit,
    onSelect: (String, String) -> Unit
) {
    val grouped = remember(categories) { categories.groupBy { it.mainCategory } }
    var selectedMain by remember { mutableStateOf(currentMain) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重新指定分类") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                grouped.forEach { (main, subs) ->
                    Text(
                        text = main,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (main == selectedMain) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMain = main }
                            .padding(vertical = 4.dp)
                    )
                    subs.forEach { sub ->
                        val isCurrent = main == currentMain && sub.subCategory == currentSub
                        Surface(
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(main, sub.subCategory) }
                        ) {
                            Text(
                                text = sub.subCategory,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
