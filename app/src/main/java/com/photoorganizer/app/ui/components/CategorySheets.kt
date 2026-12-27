package com.photoorganizer.app.ui.components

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.photoorganizer.app.data.db.CategoryDefinitionEntity
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.domain.classifier.CategoryPresetPack
import com.photoorganizer.app.domain.triage.AutoConfirmedBatch
import com.photoorganizer.app.ui.MainCategoryCardModel
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCategoryBottomSheet(
    constrainWidth: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (name: String, descriptionAndKeywords: String, rematchImmediately: Boolean) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf("") }
    var descAndKeywords by remember { mutableStateOf("") }
    var rematchNow by remember { mutableStateOf(true) }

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
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("新建自定义分类", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                Text(
                    text = "自定义描述与关键词会帮助更准确地归类",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("分类名称") },
                placeholder = { Text("例如：装修灵感、咖啡探店、手账素材", color = colors.muted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = descAndKeywords,
                onValueChange = { descAndKeywords = it },
                label = { Text("一句话描述 / 关键词（用顿号或逗号分隔）") },
                placeholder = { Text("例如：软装、灯光、家具、瓷砖配色", color = colors.muted) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                color = colors.softSurface.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("按新分类重新匹配照片", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                        Text(
                            text = "保存后立即用本地识别结果重新归类，免费且无需联网",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                    Switch(
                        checked = rematchNow,
                        onCheckedChange = { rematchNow = it },
                        colors = EditorialTheme.switchColors()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(0.8f)
                ) {
                    Text("取消", color = colors.ink)
                }
                Button(
                    onClick = {
                        onCreate(name.trim(), descAndKeywords.trim(), rematchNow)
                        onDismiss()
                    },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(if (rematchNow) "创建并匹配照片" else "保存新分类")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCategoryPickerBottomSheet(
    title: String = "选择目标分类",
    currentMain: String,
    currentSub: String,
    categories: List<CategoryDefinitionEntity>,
    constrainWidth: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (mainCategory: String, subCategory: String) -> Unit,
    onRequestCreateCategory: () -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val grouped = remember(categories) {
        categories.filter { it.isEnabled }.ifEmpty { categories }.groupBy { it.mainCategory }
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
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                Surface(
                    color = colors.accentSoft,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            onDismiss()
                            onRequestCreateCategory()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "新建分类",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                grouped.forEach { (main, subs) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = main,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.muted
                        )
                        subs.forEach { rule ->
                            val isCurrent = main == currentMain && rule.subCategory == currentSub
                            Surface(
                                color = if (isCurrent) colors.accentSoft else colors.softSurface.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isCurrent) colors.accent else colors.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelect(main, rule.subCategory)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rule.subCategory,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isCurrent) colors.accent else colors.ink
                                        )
                                        if (rule.description.isNotBlank()) {
                                            Text(
                                                text = rule.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isCurrent) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = "当前分类",
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManageCategoriesBottomSheet(
    activePresetPackId: String,
    allCards: List<MainCategoryCardModel>,
    constrainWidth: Boolean = false,
    isClusteringProposals: Boolean = false,
    isScanning: Boolean = false,
    onDismiss: () -> Unit,
    onApplyPresetPack: (CategoryPresetPack) -> Unit,
    onCreateCategory: () -> Unit,
    onRunAiAutoCluster: (() -> Unit)? = null,
    onReclassifyLocally: (() -> Unit)? = null,
    onToggleMainEnabled: (String, Boolean) -> Unit,
    onRenameMainCategory: (String, String) -> Unit,
    onDeleteMainCategory: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var renamingMain by remember { mutableStateOf<String?>(null) }
    var deletingMain by remember { mutableStateOf<String?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("分类管理与预设模板", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Text(
                        text = "0 张照片的分类会在首页自动隐藏，随时可在此启停、重命名或删除",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                TextButton(onClick = {
                    onDismiss()
                    onCreateCategory()
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(Modifier.width(2.dp))
                    Text("新建", color = colors.accent)
                }
            }

            // Preset Packs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("切换预设模板", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryPresetPack.entries.forEach { pack ->
                        val selected = activePresetPackId == pack.id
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
            }

            if (onRunAiAutoCluster != null || onReclassifyLocally != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRunAiAutoCluster != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onRunAiAutoCluster()
                            },
                            enabled = !isClusteringProposals && !isScanning,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isClusteringProposals) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.accent, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text("发现新分类", color = colors.ink, maxLines = 1)
                        }
                    }
                    if (onReclassifyLocally != null) {
                        OutlinedButton(
                            onClick = onReclassifyLocally,
                            enabled = !isScanning,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("本地重新归类", color = colors.ink, maxLines = 1)
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allCards.forEach { card ->
                    Surface(
                        color = colors.softSurface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.mainCategory,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (card.isEnabled) colors.ink else colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (card.totalCount == 0) "0 张 · 首页自动隐藏" else "${card.totalCount} 张照片",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted
                                )
                            }
                            IconButton(onClick = { renamingMain = card.mainCategory }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "重命名", tint = colors.muted, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deletingMain = card.mainCategory }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = colors.danger, modifier = Modifier.size(18.dp))
                            }
                            Switch(
                                checked = card.isEnabled,
                                onCheckedChange = { onToggleMainEnabled(card.mainCategory, it) },
                                colors = EditorialTheme.switchColors()
                            )
                        }
                    }
                }
            }
        }
    }

    renamingMain?.let { oldName ->
        var draft by remember(oldName) { mutableStateOf(oldName) }
        AlertDialog(
            onDismissRequest = { renamingMain = null },
            containerColor = colors.card,
            title = { Text("重命名分类", color = colors.ink) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("新分类名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = draft.isNotBlank() && draft.trim() != oldName,
                    onClick = {
                        onRenameMainCategory(oldName, draft.trim())
                        renamingMain = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingMain = null }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }

    deletingMain?.let { targetName ->
        AlertDialog(
            onDismissRequest = { deletingMain = null },
            containerColor = colors.card,
            title = { Text("确认删除分类「$targetName」？", color = colors.ink) },
            text = {
                Text(
                    text = "删除后该分类下的照片不会被删除，将回到待整理中",
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMainCategory(targetName)
                        deletingMain = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMain = null }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoConfirmedReviewBottomSheet(
    batch: AutoConfirmedBatch,
    constrainWidth: Boolean = false,
    onDismiss: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit,
    onReassignPhoto: (PhotoEntity) -> Unit,
    onRevertBatch: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "本次自动归档抽查 · ${batch.photos.size} 张",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink
                )
                Text(
                    text = "高把握照片已自动归入对应相册；如有偏差，可单张改类或整批退回待整理。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }

            OutlinedButton(
                onClick = {
                    onRevertBatch(batch.batchId)
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Undo,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "全部退回待整理",
                    color = colors.accent,
                    fontWeight = FontWeight.Medium
                )
            }

            HorizontalDivider(color = colors.border)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(batch.photos, key = { it.mediaId }) { photo ->
                    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
                        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
                    }
                    Surface(
                        color = colors.softSurface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenPhoto(photo) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.softSurface)
                            ) {
                                AsyncImage(
                                    model = imgModel,
                                    contentDescription = photo.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = photo.mainCategory,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory) {
                                        Surface(
                                            color = colors.accentSoft,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "#${photo.subCategory}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    val friendlyTime = remember(photo.dateTakenMs) {
                                        formatFriendlyCaptureTime(photo.dateTakenMs)
                                    }
                                    Text(
                                        text = friendlyTime,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onReassignPhoto(photo) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SwapHoriz,
                                        contentDescription = null,
                                        tint = colors.ink,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "改类",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.ink,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun formatFriendlyCaptureTime(
    dateTakenMs: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (dateTakenMs <= 0L) return "近期拍摄"
    val target = Calendar.getInstance().apply { timeInMillis = dateTakenMs }
    val now = Calendar.getInstance().apply { timeInMillis = nowMs }
    val timeStr = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(dateTakenMs))

    val sameYear = target.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "今天 $timeStr"
        sameYear && dayDiff == 1 -> "昨天 $timeStr"
        sameYear -> SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(dateTakenMs))
        else -> SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(dateTakenMs))
    }
}
