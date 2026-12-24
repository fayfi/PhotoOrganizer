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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.photoorganizer.app.domain.dedup.DuplicateGroup
import com.photoorganizer.app.domain.dedup.DuplicateGroupType
import com.photoorganizer.app.domain.dedup.PhotoSimilarityItem
import com.photoorganizer.app.ui.DuplicateSummaryState
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File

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
    var showConfirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(activeGroups) {
        selectedDeleteIds = activeGroups.flatMap { it.defaultSelectedDeleteIds }.toSet()
    }

    val allItemsMap = remember(activeGroups) {
        activeGroups.flatMap { it.items }.associateBy { it.mediaId }
    }
    val selectedBytes = remember(selectedDeleteIds, allItemsMap) {
        selectedDeleteIds.sumOf { allItemsMap[it]?.fileSize ?: 0L }
    }
    val selectedMbText = String.format("%.1f MB", selectedBytes / (1024.0 * 1024.0))

    fun toggleSelect(mediaId: Long) {
        selectedDeleteIds = if (mediaId in selectedDeleteIds) {
            selectedDeleteIds - mediaId
        } else {
            selectedDeleteIds + mediaId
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
                        text = "自动保护原图与最清晰照片",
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
                                "移入回收站 ${selectedDeleteIds.size} 张 ($selectedMbText)"
                            } else {
                                "清理 ${selectedDeleteIds.size} 张 ($selectedMbText)"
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
                                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.accent else colors.border),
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
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (selectedGroup.type == DuplicateGroupType.EXACT_MD5) {
                                "完全一致对比 · ${selectedGroup.items.size} 张（点击照片切换保留/清理）"
                            } else {
                                "相似连拍 · ${selectedGroup.items.size} 张（点击照片切换保留/清理）"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(selectedGroup.items, key = { it.mediaId }) { item ->
                                LargeComparisonPhotoCard(
                                    item = item,
                                    isRecommendedKeep = item.mediaId == selectedGroup.recommendedKeepId,
                                    keepLabel = if (selectedGroup.type == DuplicateGroupType.EXACT_MD5) "保留原图" else "最清晰",
                                    isSelectedForDelete = item.mediaId in selectedDeleteIds,
                                    onClick = { toggleSelect(item.mediaId) }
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
                        text = "自动保护原图与最清晰照片，安全释放多余空间",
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
                                "移入回收站 ${selectedDeleteIds.size} 张 ($selectedMbText)"
                            } else {
                                "清理 ${selectedDeleteIds.size} 张 ($selectedMbText)"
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
                        DuplicateGroupCard(
                            group = group,
                            selectedIds = selectedDeleteIds,
                            onToggleSelect = ::toggleSelect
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
                        "将把选中的 ${selectedDeleteIds.size} 张照片移入系统回收站（30 天可恢复），预计可释放 $selectedMbText 空间。每组中标记为「保留原图 / 最清晰」的照片不会被移除。"
                    } else {
                        "当前系统不支持回收站，删除后无法恢复。预计可释放 $selectedMbText 存储空间。每组中标记为「保留原图 / 最清晰」的照片不会被删除。"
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
    isRecommendedKeep: Boolean,
    keepLabel: String,
    isSelectedForDelete: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(item.filePath, item.contentUri) {
        File(item.filePath).takeIf { it.exists() } ?: item.contentUri
    }
    val sizeKb = item.fileSize / 1024

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.background,
        border = BorderStroke(
            width = if (isSelectedForDelete) 1.5.dp else 1.dp,
            color = if (isSelectedForDelete) colors.danger else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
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
                if (isRecommendedKeep && !isSelectedForDelete) {
                    Surface(
                        color = colors.success.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = keepLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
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
                Icon(
                    imageVector = if (isSelectedForDelete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelectedForDelete) colors.danger else Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                    text = "${item.width}×${item.height} · $sizeKb KB",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted
                )
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit
) {
    val colors = EditorialTheme.colors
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
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(group.items, key = { it.mediaId }) { item ->
                    val isKeep = item.mediaId == group.recommendedKeepId
                    val isSelectedForDelete = item.mediaId in selectedIds
                    DuplicatePhotoTile(
                        item = item,
                        isRecommendedKeep = isKeep,
                        keepLabel = if (group.type == DuplicateGroupType.EXACT_MD5) "保留原图" else "最清晰",
                        isSelectedForDelete = isSelectedForDelete,
                        onClick = { onToggleSelect(item.mediaId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DuplicatePhotoTile(
    item: PhotoSimilarityItem,
    isRecommendedKeep: Boolean,
    keepLabel: String,
    isSelectedForDelete: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(item.filePath, item.contentUri) {
        File(item.filePath).takeIf { it.exists() } ?: item.contentUri
    }
    val sizeKb = item.fileSize / 1024

    Column(
        modifier = Modifier
            .width(136.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.softSurface)
        ) {
            AsyncImage(
                model = imgModel,
                contentDescription = item.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isRecommendedKeep && !isSelectedForDelete) {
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

            Icon(
                imageVector = if (isSelectedForDelete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelectedForDelete) "已选中清理" else "保留",
                tint = if (isSelectedForDelete) colors.danger else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
            )
        }

        Text(
            text = item.fileName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.width}×${item.height} · $sizeKb KB",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted
        )
    }
}
