package com.photoorganizer.app.ui.screens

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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.domain.classifier.DefaultCategories
import com.photoorganizer.app.domain.scanner.ScanProgress
import com.photoorganizer.app.ui.MainCategoryCardModel
import java.io.File

@Composable
fun AlbumsScreen(
    isTablet: Boolean,
    cards: List<MainCategoryCardModel>,
    categories: List<CategoryDefinitionEntity>,
    selectedMainCategory: String?,
    selectedSubCategory: String?,
    selectedPhotos: List<PhotoEntity>,
    allPhotos: List<PhotoEntity>,
    totalCount: Int,
    pendingSyncCount: Int,
    hasActiveSyncHistory: Boolean,
    scanProgress: ScanProgress,
    onSelectMainCategory: (String?) -> Unit,
    onSelectSubCategory: (String?) -> Unit,
    onStartScan: () -> Unit,
    onSyncAll: () -> Unit,
    onSyncCategory: (String) -> Unit,
    onUndoLatestSync: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val activeMainForTablet = selectedMainCategory
        ?: cards.firstOrNull { it.totalCount > 0 }?.mainCategory
        ?: DefaultCategories.MAIN_CATEGORIES.first()

    Column(modifier = Modifier.fillMaxSize()) {
        // Top header bar with scan & 1-click album sync controls
        AlbumsHeaderBar(
            totalCount = totalCount,
            pendingSyncCount = pendingSyncCount,
            hasActiveSyncHistory = hasActiveSyncHistory,
            isScanning = scanProgress.isScanning,
            isTablet = isTablet,
            onStartScan = onStartScan,
            onSyncAll = onSyncAll,
            onUndoLatestSync = onUndoLatestSync
        )

        if (scanProgress.isScanning) {
            ScanProgressBanner(progress = scanProgress)
        }

        if (isTablet) {
            // REDMI K Pad / Tablet two-pane adaptive layout
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left pane: 8 main category cards
                LazyColumn(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(cards, key = { it.mainCategory }) { card ->
                        MainCategoryCard(
                            model = card,
                            selected = card.mainCategory == activeMainForTablet,
                            onClick = { onSelectMainCategory(card.mainCategory) }
                        )
                    }
                }

                // Right pane: detail grid with subcategory filter chips
                val photosForRightPane = remember(activeMainForTablet, selectedSubCategory, allPhotos) {
                    allPhotos.filter { photo ->
                        photo.mainCategory == activeMainForTablet &&
                            (selectedSubCategory == null || photo.subCategory == selectedSubCategory)
                    }
                }
                val subDefs = remember(activeMainForTablet, categories) {
                    categories.filter { it.mainCategory == activeMainForTablet }
                }
                val allInMain = remember(activeMainForTablet, allPhotos) {
                    allPhotos.filter { it.mainCategory == activeMainForTablet }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ) {
                    CategoryDetailPane(
                        mainCategory = activeMainForTablet,
                        subDefinitions = subDefs,
                        allPhotosInMain = allInMain,
                        filteredPhotos = photosForRightPane,
                        selectedSubCategory = selectedSubCategory,
                        showBackButton = false,
                        onBack = {},
                        onSelectSubCategory = onSelectSubCategory,
                        onSyncCategory = { onSyncCategory(activeMainForTablet) },
                        onOpenPhoto = onOpenPhoto
                    )
                }
            }
        } else {
            // Phone layout: switch between 8 main category grid and category detail
            if (selectedMainCategory == null) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(cards, key = { it.mainCategory }) { card ->
                        MainCategoryCard(
                            model = card,
                            selected = false,
                            onClick = { onSelectMainCategory(card.mainCategory) }
                        )
                    }
                }
            } else {
                val subDefs = remember(selectedMainCategory, categories) {
                    categories.filter { it.mainCategory == selectedMainCategory }
                }
                val allInMain = remember(selectedMainCategory, allPhotos) {
                    allPhotos.filter { it.mainCategory == selectedMainCategory }
                }
                CategoryDetailPane(
                    mainCategory = selectedMainCategory,
                    subDefinitions = subDefs,
                    allPhotosInMain = allInMain,
                    filteredPhotos = selectedPhotos,
                    selectedSubCategory = selectedSubCategory,
                    showBackButton = true,
                    onBack = { onSelectMainCategory(null) },
                    onSelectSubCategory = onSelectSubCategory,
                    onSyncCategory = { onSyncCategory(selectedMainCategory) },
                    onOpenPhoto = onOpenPhoto
                )
            }
        }
    }
}

@Composable
private fun AlbumsHeaderBar(
    totalCount: Int,
    pendingSyncCount: Int,
    hasActiveSyncHistory: Boolean,
    isScanning: Boolean,
    isTablet: Boolean,
    onStartScan: () -> Unit,
    onSyncAll: () -> Unit,
    onUndoLatestSync: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("拾光分类 · 相册预览", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "已索引 $totalCount 张 · 待同步系统相册 $pendingSyncCount 张（扫描不移动原图）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isTablet) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onStartScan, enabled = !isScanning) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanning) "扫描中..." else "一键扫描")
                        }
                        FilledTonalButton(onClick = onSyncAll, enabled = pendingSyncCount > 0 && !isScanning) {
                            Icon(Icons.Default.FolderCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("一键同步到系统相册")
                        }
                        if (hasActiveSyncHistory) {
                            OutlinedButton(onClick = onUndoLatestSync, enabled = !isScanning) {
                                Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("撤销同步")
                            }
                        }
                    }
                }
            }

            if (!isTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartScan,
                        enabled = !isScanning,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isScanning) "扫描中" else "一键扫描")
                    }
                    FilledTonalButton(
                        onClick = onSyncAll,
                        enabled = pendingSyncCount > 0 && !isScanning,
                        modifier = Modifier.weight(1.3f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("同步系统相册")
                    }
                    if (hasActiveSyncHistory) {
                        OutlinedButton(
                            onClick = onUndoLatestSync,
                            enabled = !isScanning,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanProgressBanner(progress: ScanProgress) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = progress.phase,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (progress.total > 0) {
                    Text(
                        text = "${(progress.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            if (progress.total > 0) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (progress.currentFileName.isNotBlank()) {
                Text(
                    text = "正在分析：${progress.currentFileName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun MainCategoryCard(
    model: MainCategoryCardModel,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Representative thumbnail strip (up to 4)
            if (model.previewPhotos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    model.previewPhotos.take(4).forEach { photo ->
                        val imgModel: Any = remember(photo.filePath, photo.contentUri) {
                            File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
                        }
                        AsyncImage(
                            model = imgModel,
                            contentDescription = photo.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                }
            }

            Text(
                text = model.mainCategory,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${model.totalCount} 张照片",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (model.pendingSyncCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "待同步 ${model.pendingSyncCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDetailPane(
    mainCategory: String,
    subDefinitions: List<CategoryDefinitionEntity>,
    allPhotosInMain: List<PhotoEntity>,
    filteredPhotos: List<PhotoEntity>,
    selectedSubCategory: String?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSelectSubCategory: (String?) -> Unit,
    onSyncCategory: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val subCounts = remember(allPhotosInMain) {
        allPhotosInMain.groupingBy { it.subCategory }.eachCount()
    }
    val subNames = remember(subDefinitions, subCounts) {
        val defined = subDefinitions.map { it.subCategory }
        (defined + subCounts.keys).distinct()
    }
    val pendingInThisMain = remember(allPhotosInMain) {
        allPhotosInMain.count { it.syncStatus == SyncStatus.VIRTUAL }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
                Column {
                    Text(
                        text = mainCategory,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "一级相册目录：Pictures/拾光分类/$mainCategory",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pendingInThisMain > 0) {
                FilledTonalButton(onClick = onSyncCategory) {
                    Text("同步本类 ($pendingInThisMain)")
                }
            }
        }

        // Subcategory / tag filter chips at top
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = selectedSubCategory == null,
                    onClick = { onSelectSubCategory(null) },
                    label = { Text("全部 (${allPhotosInMain.size})") }
                )
            }
            items(subNames, key = { it }) { sub ->
                val cnt = subCounts[sub] ?: 0
                FilterChip(
                    selected = selectedSubCategory == sub,
                    onClick = { onSelectSubCategory(if (selectedSubCategory == sub) null else sub) },
                    label = { Text("$sub ($cnt)") }
                )
            }
        }

        if (filteredPhotos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (allPhotosInMain.isEmpty()) {
                        "该分类暂无照片，点击上方「一键扫描」开始离线整理"
                    } else {
                        "该子标签下暂无照片"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredPhotos, key = { it.mediaId }) { photo ->
                    PhotoGridTile(photo = photo, onClick = { onOpenPhoto(photo) })
                }
            }
        }
    }
}

@Composable
private fun PhotoGridTile(photo: PhotoEntity, onClick: () -> Unit) {
    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = imgModel,
            contentDescription = photo.fileName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Top-right badges (Privacy shield + Synced)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (photo.isPrivateLocalOnly) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "隐私保护",
                        tint = Color(0xFFFFD166),
                        modifier = Modifier
                            .padding(4.dp)
                            .size(14.dp)
                    )
                }
            }
            if (photo.syncStatus == SyncStatus.SYNCED) {
                Surface(
                    color = Color(0xFF1B5E20).copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Icon(
                        Icons.Default.CloudDone,
                        contentDescription = "已同步",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(14.dp)
                    )
                }
            }
        }

        // Bottom subcategory pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.52f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = photo.subCategory,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
