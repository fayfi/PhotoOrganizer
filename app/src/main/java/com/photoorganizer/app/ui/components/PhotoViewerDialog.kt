package com.photoorganizer.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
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
import com.photoorganizer.app.domain.triage.TriageEngine
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    val isTabletOrLarger = layoutTier.isTabletOrLarger

    var showChrome by remember { mutableStateOf(true) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showSubTagDialog by remember { mutableStateOf(false) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember(photo.mediaId) { mutableFloatStateOf(1f) }
    var panOffset by remember(photo.mediaId) { mutableStateOf(Offset.Zero) }

    val hasDistinctSubTag = photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Layer 1: Immersive Full-Screen Photo Viewport (~95%+ dedicated to the photo)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0F12))
                .pointerInput(photo.mediaId) {
                    detectTapGestures(
                        onTap = { showChrome = !showChrome },
                        onDoubleTap = {
                            if (zoomScale > 1.05f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.2f
                            }
                        }
                    )
                }
                .pointerInput(photo.mediaId) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                        zoomScale = nextScale
                        panOffset = if (nextScale > 1.01f) {
                            Offset(
                                x = (panOffset.x + pan.x).coerceIn(-600f * nextScale, 600f * nextScale),
                                y = (panOffset.y + pan.y).coerceIn(-600f * nextScale, 600f * nextScale)
                            )
                        } else {
                            Offset.Zero
                        }
                    }
                }
        ) {
            PhotoImageContent(
                photo = photo,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )

            // Minimal Top Overlay Bar: Back/Close (left) + ⓘ Info (right)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = { showDetailsSheet = true },
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "照片详情",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Minimal Bottom Compact Bar: ONLY Category + Sub-tag + compact Privacy Lock toggle
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val density = LocalDensity.current
                val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
                val extraBottomPadding = if (navBarBottomDp == 0.dp) 48.dp else 16.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = extraBottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (isTabletOrLarger) it.widthIn(max = 560.dp) else it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            // 1-tap Category pill
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showCategoryPicker = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = photo.mainCategory,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "修改分类",
                                        tint = Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }

                            // 1-tap Sub-tag pill
                            Surface(
                                color = Color.Black.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showSubTagDialog = true }
                            ) {
                                Text(
                                    text = if (hasDistinctSubTag) "#${photo.subCategory}" else "+ 子标签",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (photo.isPrivateLocalOnly) {
                            Spacer(Modifier.width(10.dp))

                            // Only shown for private local-only photos; tapping opens Layer 2 details
                            Surface(
                                color = Color(0x3DF5D08A),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0x99F5D08A)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showDetailsSheet = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = "仅本地处理",
                                        tint = Color(0xFFF5D08A),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "仅本地",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFFF5D08A),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Layer 2: On-Demand "照片详情" ModalBottomSheet
    if (showDetailsSheet) {
        PhotoDetailsBottomSheet(
            photo = photo,
            constrainWidth = isTabletOrLarger,
            onDismiss = { showDetailsSheet = false },
            onTogglePrivacy = onTogglePrivacy,
            onCopyOcr = {
                clipboard.setText(AnnotatedString(photo.ocrText))
                onCopiedText("已复制识别文字")
            }
        )
    }

    if (showCategoryPicker) {
        QuickCategoryPickerBottomSheet(
            title = "修改所属分类",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoDetailsBottomSheet(
    photo: PhotoEntity,
    constrainWidth: Boolean,
    onDismiss: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onCopyOcr: () -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var ocrExpanded by remember(photo.mediaId) { mutableStateOf(false) }

    val methodLabel = remember(photo.classificationSource) {
        when (ClassificationSource.fromCode(photo.classificationSource)) {
            ClassificationSource.LOCAL_AI -> "本地识别"
            ClassificationSource.CLOUD_SHEET -> "云端识别"
            ClassificationSource.RULE -> "来源识别"
            ClassificationSource.MANUAL -> "手动归类"
            ClassificationSource.UNCLASSIFIED -> "待整理"
        }
    }
    val reasonText = remember(photo.classificationReason, photo.imageLabels) {
        TriageEngine.conciseReason(photo)
    }
    val displayPath = remember(photo.filePath) {
        photo.filePath.removePrefix("/storage/emulated/0/")
    }
    val displaySyncedPath = remember(photo.syncedPath, photo.mainCategory) {
        photo.syncedPath?.removePrefix("/storage/emulated/0/") ?: "Pictures/拾光分类/${photo.mainCategory}"
    }
    val dateFormatted = remember(photo.dateTakenMs, photo.dateModifiedSec) {
        val ts = if (photo.dateTakenMs > 0L) photo.dateTakenMs else photo.dateModifiedSec * 1000L
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(ts))
    }
    val sizeMb = remember(photo.fileSize) {
        String.format(Locale.US, "%.2f MB", photo.fileSize / (1024.0 * 1024.0))
    }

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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "照片详情",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink
            )

            // 1. 识别信息
            DetailSectionCard(title = "识别信息") {
                DetailKeyValueRow(label = "识别方式", value = methodLabel)
                DetailKeyValueRow(label = "识别理由", value = reasonText)
            }

            // 2. 同步状态
            DetailSectionCard(title = "同步状态") {
                val isSyncedOrOutOfSync = photo.syncStatus == SyncStatus.SYNCED ||
                    photo.syncStatus == SyncStatus.OUT_OF_SYNC
                DetailKeyValueRow(
                    label = "当前状态",
                    value = when (photo.syncStatus) {
                        SyncStatus.SYNCED -> "已同步至系统相册"
                        SyncStatus.OUT_OF_SYNC -> "分类已变更，待同步更新系统相册"
                        else -> "仅在应用内整理"
                    }
                )
                if (isSyncedOrOutOfSync) {
                    DetailKeyValueRow(
                        label = "系统相册位置",
                        value = displaySyncedPath
                    )
                }
            }

            // 3. 图片中的文字
            DetailSectionCard(
                title = "图片中的文字",
                headerAction = {
                    if (photo.ocrText.isNotBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onCopyOcr,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = colors.ink,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("复制文字", style = MaterialTheme.typography.labelSmall, color = colors.ink)
                            }
                        }
                    }
                }
            ) {
                if (photo.ocrText.isBlank()) {
                    Text(
                        text = "未识别到文字",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = photo.ocrText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink,
                            maxLines = if (ocrExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (photo.ocrText.length > 90 || photo.ocrText.count { it == '\n' } >= 3) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { ocrExpanded = !ocrExpanded }
                                .padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = if (ocrExpanded) "收起文字" else "展开全部文字",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent
                            )
                            Icon(
                                imageVector = if (ocrExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 4. 文件信息
            DetailSectionCard(title = "文件信息") {
                DetailKeyValueRow(label = "文件名", value = photo.fileName)
                DetailKeyValueRow(label = "拍摄 / 修改日期", value = dateFormatted)
                DetailKeyValueRow(label = "分辨率与大小", value = "${photo.width}×${photo.height} · $sizeMb")
                if (!photo.sourceAppLabel.isNullOrBlank()) {
                    DetailKeyValueRow(label = "来源应用", value = photo.sourceAppLabel)
                }
                DetailKeyValueRow(label = "存储位置", value = displayPath)
            }

            // 5. 仅本地处理
            Surface(
                color = colors.softSurface.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (photo.isPrivateLocalOnly) colors.accent.copy(alpha = 0.35f) else colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "仅本地处理（不发给云端 AI）",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink
                        )
                        Text(
                            text = if (photo.isPrivateLocalOnly && !photo.privacyReason.isNullOrBlank()) {
                                photo.privacyReason
                            } else {
                                "开启后仅在手机本地识别，不会上传到任何云端模型"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Switch(
                        checked = photo.isPrivateLocalOnly,
                        onCheckedChange = { onTogglePrivacy() },
                        colors = EditorialTheme.switchColors()
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.softSurface.copy(alpha = 0.58f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
                headerAction?.invoke()
            }
            HorizontalDivider(color = colors.border.copy(alpha = 0.7f))
            content()
        }
    }
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String
) {
    val colors = EditorialTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink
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
