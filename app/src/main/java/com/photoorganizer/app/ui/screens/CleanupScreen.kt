package com.photoorganizer.app.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.photoorganizer.app.domain.dedup.DuplicateGroup
import com.photoorganizer.app.domain.dedup.DuplicateGroupType
import com.photoorganizer.app.domain.dedup.PhotoSimilarityItem
import com.photoorganizer.app.domain.dedup.WinningSpec
import com.photoorganizer.app.ui.DuplicateSummaryState
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CleanupScreen(
    layoutTier: WindowLayoutTier,
    duplicatesState: DuplicateSummaryState,
    onDeleteSelected: (Set<Long>) -> Unit
) {
    val colors = EditorialTheme.colors
    val useSystemTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    var selectedTab by remember { mutableStateOf(DuplicateGroupType.EXACT_MD5) }
    val activeGroups = if (selectedTab == DuplicateGroupType.EXACT_MD5) {
        duplicatesState.exactGroups
    } else {
        duplicatesState.similarGroups
    }

    var selectedDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var customKeeperByGroup by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(activeGroups) {
        val validGroupIds = activeGroups.map { it.groupId }.toSet()
        val retainedKeepers = customKeeperByGroup.filterKeys { it in validGroupIds }
        customKeeperByGroup = retainedKeepers
        selectedDeleteIds = activeGroups.flatMap { group ->
            val keeperId = retainedKeepers[group.groupId] ?: group.recommendedKeepId
            group.items.filter { it.mediaId != keeperId }.map { it.mediaId }
        }.toSet()
    }

    val allItemsMap = remember(activeGroups) {
        activeGroups.flatMap { it.items }.associateBy { it.mediaId }
    }
    val selectedBytes = remember(selectedDeleteIds, allItemsMap) {
        selectedDeleteIds.sumOf { allItemsMap[it]?.fileSize ?: 0L }
    }
    val selectedSizeText = remember(selectedBytes) { formatCleanupTotalSize(selectedBytes) }

    fun toggleSelect(mediaId: Long) {
        selectedDeleteIds = if (mediaId in selectedDeleteIds) {
            selectedDeleteIds - mediaId
        } else {
            selectedDeleteIds + mediaId
        }
    }

    fun swapKeeper(group: DuplicateGroup, newKeepId: Long) {
        val previousKeepId = customKeeperByGroup[group.groupId] ?: group.recommendedKeepId
        selectedDeleteIds = group.swapKeeperInSelection(
            newKeepId = newKeepId,
            previousKeepId = previousKeepId,
            currentSelectedDeleteIds = selectedDeleteIds
        )
        customKeeperByGroup = customKeeperByGroup + (group.groupId to newKeepId)
    }

    fun handleCardTap(group: DuplicateGroup, item: PhotoSimilarityItem) {
        val isMarkedDelete = item.mediaId in selectedDeleteIds
        if (isMarkedDelete) {
            // Tapping a non-keeper promotes it as the kept photo and updates trash selection
            swapKeeper(group, item.mediaId)
        } else {
            toggleSelect(item.mediaId)
        }
    }

    if (layoutTier.isTabletLandscape) {
        var selectedGroupId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(activeGroups) {
            if (activeGroups.isNotEmpty() && activeGroups.none { it.groupId == selectedGroupId }) {
                selectedGroupId = activeGroups.first().groupId
            } else if (activeGroups.isEmpty()) {
                selectedGroupId = null
            }
        }
        val selectedGroup = remember(selectedGroupId, activeGroups) {
            activeGroups.firstOrNull { it.groupId == selectedGroupId } ?: activeGroups.firstOrNull()
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Left Pane: Controls + Duplicate Groups List
            Column(
                modifier = Modifier
                    .width(310.dp)
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("重复清理", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                    Text(
                        text = "按客观参数推荐保留项，点击可自由切换",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }

                if (activeGroups.isNotEmpty()) {
                    Button(
                        onClick = { showConfirmDelete = true },
                        enabled = selectedDeleteIds.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.danger,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (useSystemTrash) {
                                "移入回收站 ${selectedDeleteIds.size} 张 ($selectedSizeText)"
                            } else {
                                "清理 ${selectedDeleteIds.size} 张 ($selectedSizeText)"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                CleanupModeChips(
                    selectedTab = selectedTab,
                    exactCount = duplicatesState.exactGroups.size,
                    similarCount = duplicatesState.similarGroups.size,
                    onSelectTab = { selectedTab = it }
                )

                if (activeGroups.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedTab == DuplicateGroupType.EXACT_MD5) {
                                "暂未发现完全相同的重复照片"
                            } else {
                                "暂未发现相似连拍照片"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(activeGroups, key = { it.groupId }) { group ->
                            val isSelected = selectedGroup?.groupId == group.groupId
                            val markedCount = group.items.count { it.mediaId in selectedDeleteIds }
                            val firstItem = group.items.firstOrNull()
                            val thumbModel: Any? = remember(firstItem?.filePath, firstItem?.contentUri) {
                                firstItem?.let { File(it.filePath).takeIf { f -> f.exists() } ?: it.contentUri }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) colors.accentSoft else colors.card,
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) colors.accent else colors.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedGroupId = group.groupId }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.softSurface)
                                    ) {
                                        if (thumbModel != null) {
                                            AsyncImage(
                                                model = thumbModel,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (group.type == DuplicateGroupType.EXACT_MD5) {
                                                "完全一致 · ${group.items.size} 张"
                                            } else {
                                                "相似连拍 · ${group.items.size} 张"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.ink
                                        )
                                        Text(
                                            text = "已选待清理 $markedCount 张",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (markedCount > 0) colors.danger else colors.muted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(colors.border)
            )

            // Right Pane: Large Side-by-Side Comparison Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.card)
                    .padding(20.dp)
            ) {
                if (selectedGroup == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "暂无可对比的重复照片组",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted
                        )
                    }
                } else {
                    val activeKeeperId = customKeeperByGroup[selectedGroup.groupId] ?: selectedGroup.recommendedKeepId
                    val isCustomSwapped = activeKeeperId != selectedGroup.recommendedKeepId
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selectedGroup.type == DuplicateGroupType.EXACT_MD5) {
                                    "完全一致对比 · ${selectedGroup.items.size} 张"
                                } else {
                                    "相似连拍对比 · ${selectedGroup.items.size} 张"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Surface(
                                color = if (isCustomSwapped) colors.accentSoft else colors.successSoft,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (isCustomSwapped) "已手动切换保留项" else selectedGroup.keepReason.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isCustomSwapped) colors.accent else colors.success,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(selectedGroup.items, key = { it.mediaId }) { item ->
                                val isCurrentKeeper = item.mediaId == activeKeeperId
                                val isDefaultRecommended = item.mediaId == selectedGroup.recommendedKeepId
                                val isSelectedForDelete = item.mediaId in selectedDeleteIds
                                LargeComparisonPhotoCard(
                                    item = item,
                                    isCurrentKeeper = isCurrentKeeper,
                                    isDefaultRecommended = isDefaultRecommended,
                                    keepBadgeText = if (isDefaultRecommended) {
                                        selectedGroup.keepReason.badgeLabel
                                    } else {
                                        "已选保留"
                                    },
                                    winningSpec = if (isDefaultRecommended) selectedGroup.keepReason.winningSpec else WinningSpec.NONE,
                                    isSelectedForDelete = isSelectedForDelete,
                                    onCardClick = { handleCardTap(selectedGroup, item) },
                                    onToggleCheck = { toggleSelect(item.mediaId) },
                                    onPromoteAsKeeper = { swapKeeper(selectedGroup, item.mediaId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Phone Portrait & Tablet Portrait single-pane layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("重复清理", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                    Text(
                        text = "按客观参数推荐保留项，可自由切换保留哪张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                if (activeGroups.isNotEmpty()) {
                    Button(
                        onClick = { showConfirmDelete = true },
                        enabled = selectedDeleteIds.isNotEmpty(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.danger,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (useSystemTrash) {
                                "移入回收站 ${selectedDeleteIds.size} 张 ($selectedSizeText)"
                            } else {
                                "清理 ${selectedDeleteIds.size} 张 ($selectedSizeText)"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            CleanupModeChips(
                selectedTab = selectedTab,
                exactCount = duplicatesState.exactGroups.size,
                similarCount = duplicatesState.similarGroups.size,
                onSelectTab = { selectedTab = it }
            )

            if (activeGroups.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text(
                            text = if (selectedTab == DuplicateGroupType.EXACT_MD5) {
                                "暂未发现完全相同的重复照片"
                            } else {
                                "暂未发现相似连拍照片"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 108.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(activeGroups, key = { it.groupId }) { group ->
                        val activeKeeperId = customKeeperByGroup[group.groupId] ?: group.recommendedKeepId
                        DuplicateGroupCard(
                            group = group,
                            activeKeeperId = activeKeeperId,
                            selectedIds = selectedDeleteIds,
                            onCardTap = { item -> handleCardTap(group, item) },
                            onToggleSelect = ::toggleSelect,
                            onPromoteAsKeeper = { mediaId -> swapKeeper(group, mediaId) }
                        )
                    }
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = if (useSystemTrash) {
                        "移入回收站（30 天可恢复）"
                    } else {
                        "确认永久删除选中的 ${selectedDeleteIds.size} 张照片？"
                    },
                    color = colors.ink
                )
            },
            text = {
                Text(
                    text = if (useSystemTrash) {
                        "将把选中的 ${selectedDeleteIds.size} 张照片移入系统回收站（30 天可恢复），预计可释放 $selectedSizeText 空间。每组中标记为保留的照片不会被移除。"
                    } else {
                        "当前系统不支持回收站，删除后无法恢复。预计可释放 $selectedSizeText 存储空间。每组中标记为保留的照片不会被删除。"
                    },
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedDeleteIds
                        showConfirmDelete = false
                        onDeleteSelected(toDelete)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) {
                    Text(if (useSystemTrash) "移入回收站（30 天可恢复）" else "确认永久删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }
}

internal fun formatCleanupTotalSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (bytes >= 1024L * 1024L) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}

private fun formatPhotoSizeSpec(bytes: Long): String = formatCleanupTotalSize(bytes)

private fun formatPhotoTimeSpec(dateTakenMs: Long): String {
    if (dateTakenMs <= 0L) return ""
    val fmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    return fmt.format(Date(dateTakenMs))
}

@Composable
private fun buildSpecAnnotatedString(
    item: PhotoSimilarityItem,
    winningSpec: WinningSpec
): AnnotatedString {
    val colors = EditorialTheme.colors
    val resText = "${item.width}×${item.height}"
    val sizeText = formatPhotoSizeSpec(item.fileSize)
    val timeText = formatPhotoTimeSpec(item.dateTakenMs)
    val highlightStyle = SpanStyle(color = colors.accent, fontWeight = FontWeight.SemiBold)
    val mutedStyle = SpanStyle(color = colors.muted)

    return buildAnnotatedString {
        withStyle(if (winningSpec == WinningSpec.RESOLUTION) highlightStyle else mutedStyle) {
            append(resText)
        }
        withStyle(mutedStyle) { append(" · ") }
        withStyle(if (winningSpec == WinningSpec.FILE_SIZE) highlightStyle else mutedStyle) {
            append(sizeText)
        }
        if (timeText.isNotEmpty()) {
            withStyle(mutedStyle) { append(" · ") }
            withStyle(if (winningSpec == WinningSpec.TIME) highlightStyle else mutedStyle) {
                append(timeText)
            }
        }
    }
}

@Composable
private fun CleanupModeChips(
    selectedTab: DuplicateGroupType,
    exactCount: Int,
    similarCount: Int,
    onSelectTab: (DuplicateGroupType) -> Unit
) {
    val colors = EditorialTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val md5Selected = selectedTab == DuplicateGroupType.EXACT_MD5
        FilterChip(
            selected = md5Selected,
            onClick = { onSelectTab(DuplicateGroupType.EXACT_MD5) },
            label = { Text("完全重复 ($exactCount)") },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.card,
                labelColor = colors.ink,
                selectedContainerColor = colors.accentSoft,
                selectedLabelColor = colors.accent
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = md5Selected,
                borderColor = colors.border,
                selectedBorderColor = colors.accent
            )
        )
        val dhashSelected = selectedTab == DuplicateGroupType.SIMILAR_DHASH
        FilterChip(
            selected = dhashSelected,
            onClick = { onSelectTab(DuplicateGroupType.SIMILAR_DHASH) },
            label = { Text("相似连拍 ($similarCount)") },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.card,
                labelColor = colors.ink,
                selectedContainerColor = colors.accentSoft,
                selectedLabelColor = colors.accent
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = dhashSelected,
                borderColor = colors.border,
                selectedBorderColor = colors.accent
            )
        )
    }
}

@Composable
private fun LargeComparisonPhotoCard(
    item: PhotoSimilarityItem,
    isCurrentKeeper: Boolean,
    isDefaultRecommended: Boolean,
    keepBadgeText: String,
    winningSpec: WinningSpec,
    isSelectedForDelete: Boolean,
    onCardClick: () -> Unit,
    onToggleCheck: () -> Unit,
    onPromoteAsKeeper: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(item.filePath, item.contentUri) {
        File(item.filePath).takeIf { it.exists() } ?: item.contentUri
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.background,
        border = BorderStroke(
            width = if (isSelectedForDelete || isCurrentKeeper) 1.5.dp else 1.dp,
            color = when {
                isSelectedForDelete -> colors.danger
                isCurrentKeeper -> colors.success
                else -> colors.border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onCardClick)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .background(colors.softSurface)
            ) {
                AsyncImage(
                    model = imgModel,
                    contentDescription = item.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isCurrentKeeper && !isSelectedForDelete) {
                    Surface(
                        color = colors.success.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = keepBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                } else if (isSelectedForDelete) {
                    Surface(
                        color = colors.danger.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "待清理",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleCheck)
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = if (isSelectedForDelete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (isSelectedForDelete) "已选中清理" else "保留",
                        tint = if (isSelectedForDelete) colors.danger else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildSpecAnnotatedString(item, winningSpec),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isSelectedForDelete || !isCurrentKeeper) {
                    Surface(
                        color = colors.accentSoft,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onPromoteAsKeeper)
                    ) {
                        Text(
                            text = "保留这张",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    activeKeeperId: Long,
    selectedIds: Set<Long>,
    onCardTap: (PhotoSimilarityItem) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onPromoteAsKeeper: (Long) -> Unit
) {
    val colors = EditorialTheme.colors
    val isCustomSwapped = activeKeeperId != group.recommendedKeepId
    val headerLabel = if (group.type == DuplicateGroupType.EXACT_MD5) {
        "完全一致 · ${group.items.size} 张"
    } else {
        "相似连拍 · ${group.items.size} 张"
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink
                )
                Surface(
                    color = if (isCustomSwapped) colors.accentSoft else colors.successSoft,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (isCustomSwapped) "已手动切换保留" else group.keepReason.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isCustomSwapped) colors.accent else colors.success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(group.items, key = { it.mediaId }) { item ->
                    val isCurrentKeeper = item.mediaId == activeKeeperId
                    val isDefaultRecommended = item.mediaId == group.recommendedKeepId
                    val isSelectedForDelete = item.mediaId in selectedIds
                    DuplicatePhotoTile(
                        item = item,
                        isCurrentKeeper = isCurrentKeeper,
                        keepLabel = if (isDefaultRecommended) group.keepReason.shortBadgeLabel else "已选保留",
                        winningSpec = if (isDefaultRecommended) group.keepReason.winningSpec else WinningSpec.NONE,
                        isSelectedForDelete = isSelectedForDelete,
                        onCardClick = { onCardTap(item) },
                        onToggleCheck = { onToggleSelect(item.mediaId) },
                        onPromoteAsKeeper = { onPromoteAsKeeper(item.mediaId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DuplicatePhotoTile(
    item: PhotoSimilarityItem,
    isCurrentKeeper: Boolean,
    keepLabel: String,
    winningSpec: WinningSpec,
    isSelectedForDelete: Boolean,
    onCardClick: () -> Unit,
    onToggleCheck: () -> Unit,
    onPromoteAsKeeper: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(item.filePath, item.contentUri) {
        File(item.filePath).takeIf { it.exists() } ?: item.contentUri
    }

    Column(
        modifier = Modifier
            .width(152.dp)
            .clickable(onClick = onCardClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.softSurface)
        ) {
            AsyncImage(
                model = imgModel,
                contentDescription = item.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isCurrentKeeper && !isSelectedForDelete) {
                Surface(
                    color = colors.success.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = keepLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else if (isSelectedForDelete) {
                Surface(
                    color = colors.danger.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "待清理",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleCheck)
                    .padding(2.dp)
            ) {
                Icon(
                    imageVector = if (isSelectedForDelete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (isSelectedForDelete) "已选中清理" else "保留",
                    tint = if (isSelectedForDelete) colors.danger else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Text(
            text = item.fileName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = buildSpecAnnotatedString(item, winningSpec),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isSelectedForDelete || !isCurrentKeeper) {
            Surface(
                color = colors.accentSoft,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onPromoteAsKeeper)
            ) {
                Text(
                    text = "保留这张",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}
