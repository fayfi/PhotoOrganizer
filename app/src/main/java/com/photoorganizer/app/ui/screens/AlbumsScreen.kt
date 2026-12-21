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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.photoorganizer.app.domain.cloud.CloudClusterProposal
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.scanner.ScanProgress
import com.photoorganizer.app.domain.triage.TriageEngine
import com.photoorganizer.app.ui.MainCategoryCardModel
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File

@Composable
fun AlbumsScreen(
    isTablet: Boolean,
    visibleCards: List<MainCategoryCardModel>,
    hiddenEmptyCount: Int,
    categories: List<CategoryDefinitionEntity>,
    pendingInboxPhotos: List<PhotoEntity>,
    aiClusterProposals: List<CloudClusterProposal>,
    isClusteringProposals: Boolean,
    selectedMainCategory: String?,
    selectedSubCategory: String?,
    selectedPhotos: List<PhotoEntity>,
    allPhotos: List<PhotoEntity>,
    totalCount: Int,
    pendingSyncCount: Int,
    hasActiveSyncHistory: Boolean,
    scanProgress: ScanProgress,
    cloudConfig: CloudConfig,
    onOpenAiEngine: () -> Unit,
    onSelectMainCategory: (String?) -> Unit,
    onSelectSubCategory: (String?) -> Unit,
    onStartScan: () -> Unit,
    onConfirmPendingPhoto: (Long) -> Unit,
    onConfirmAllPending: () -> Unit,
    onReassignPendingPhoto: (PhotoEntity) -> Unit,
    onRunAiAutoCluster: () -> Unit,
    onAcceptClusterProposal: (CloudClusterProposal) -> Unit,
    onDismissClusterProposal: (String) -> Unit,
    onOpenCreateCategory: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSyncAll: () -> Unit,
    onSyncCategory: (String) -> Unit,
    onUndoLatestSync: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val colors = EditorialTheme.colors

    // Phone Album Detail View
    if (!isTablet && selectedMainCategory != null) {
        val subDefs = remember(selectedMainCategory, categories) {
            categories.filter { it.mainCategory == selectedMainCategory }
        }
        val allInMain = remember(selectedMainCategory, allPhotos) {
            allPhotos.filter { it.mainCategory == selectedMainCategory }
        }
        AlbumDetailPane(
            mainCategory = selectedMainCategory,
            subDefinitions = subDefs,
            allPhotosInMain = allInMain,
            filteredPhotos = selectedPhotos,
            selectedSubCategory = selectedSubCategory,
            showBackButton = true,
            isTablet = false,
            onBack = { onSelectMainCategory(null) },
            onSelectSubCategory = onSelectSubCategory,
            onSyncCategory = { onSyncCategory(selectedMainCategory) },
            onOpenPhoto = onOpenPhoto
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Editorial Top Bar: Left title + Right [AI Engine capsule pill] + [Scan circular button]
        HomeTopBar(
            totalCount = totalCount,
            cloudConfig = cloudConfig,
            isScanning = scanProgress.isScanning,
            onOpenAiEngine = onOpenAiEngine,
            onStartScan = onStartScan
        )

        if (scanProgress.isScanning) {
            ScanProgressBanner(progress = scanProgress)
        }

        if (isTablet) {
            val activeMainForTablet = selectedMainCategory
                ?: visibleCards.firstOrNull()?.mainCategory

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left pane: Pending Triage Inbox + Dynamic Live Albums
                HomeSchemeCFeed(
                    isTablet = true,
                    pendingInboxPhotos = pendingInboxPhotos,
                    aiClusterProposals = aiClusterProposals,
                    isClusteringProposals = isClusteringProposals,
                    allPhotos = allPhotos,
                    visibleCards = visibleCards,
                    hiddenEmptyCount = hiddenEmptyCount,
                    selectedMainCategory = activeMainForTablet,
                    totalCount = totalCount,
                    pendingSyncCount = pendingSyncCount,
                    hasActiveSyncHistory = hasActiveSyncHistory,
                    isScanning = scanProgress.isScanning,
                    onStartScan = onStartScan,
                    onConfirmPendingPhoto = onConfirmPendingPhoto,
                    onConfirmAllPending = onConfirmAllPending,
                    onReassignPendingPhoto = onReassignPendingPhoto,
                    onRunAiAutoCluster = onRunAiAutoCluster,
                    onAcceptClusterProposal = onAcceptClusterProposal,
                    onDismissClusterProposal = onDismissClusterProposal,
                    onOpenCreateCategory = onOpenCreateCategory,
                    onOpenManageCategories = onOpenManageCategories,
                    onSelectMainCategory = onSelectMainCategory,
                    onSyncAll = onSyncAll,
                    onUndoLatestSync = onUndoLatestSync,
                    onOpenPhoto = onOpenPhoto,
                    modifier = Modifier
                        .width(400.dp)
                        .fillMaxHeight()
                )

                // Right pane: Selected Album Detail Grid
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    if (activeMainForTablet == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.PhotoLibrary,
                                    contentDescription = null,
                                    tint = colors.muted.copy(alpha = 0.55f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "点击右上角扫描按钮，开始智能整理相册",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.muted
                                )
                            }
                        }
                    } else {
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

                        AlbumDetailPane(
                            mainCategory = activeMainForTablet,
                            subDefinitions = subDefs,
                            allPhotosInMain = allInMain,
                            filteredPhotos = photosForRightPane,
                            selectedSubCategory = selectedSubCategory,
                            showBackButton = false,
                            isTablet = true,
                            onBack = {},
                            onSelectSubCategory = onSelectSubCategory,
                            onSyncCategory = { onSyncCategory(activeMainForTablet) },
                            onOpenPhoto = onOpenPhoto
                        )
                    }
                }
            }
        } else {
            // Phone Portrait Scheme C Homepage
            HomeSchemeCFeed(
                isTablet = false,
                pendingInboxPhotos = pendingInboxPhotos,
                aiClusterProposals = aiClusterProposals,
                isClusteringProposals = isClusteringProposals,
                allPhotos = allPhotos,
                visibleCards = visibleCards,
                hiddenEmptyCount = hiddenEmptyCount,
                selectedMainCategory = null,
                totalCount = totalCount,
                pendingSyncCount = pendingSyncCount,
                hasActiveSyncHistory = hasActiveSyncHistory,
                isScanning = scanProgress.isScanning,
                onStartScan = onStartScan,
                onConfirmPendingPhoto = onConfirmPendingPhoto,
                onConfirmAllPending = onConfirmAllPending,
                onReassignPendingPhoto = onReassignPendingPhoto,
                onRunAiAutoCluster = onRunAiAutoCluster,
                onAcceptClusterProposal = onAcceptClusterProposal,
                onDismissClusterProposal = onDismissClusterProposal,
                onOpenCreateCategory = onOpenCreateCategory,
                onOpenManageCategories = onOpenManageCategories,
                onSelectMainCategory = onSelectMainCategory,
                onSyncAll = onSyncAll,
                onUndoLatestSync = onUndoLatestSync,
                onOpenPhoto = onOpenPhoto,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun HomeTopBar(
    totalCount: Int,
    cloudConfig: CloudConfig,
    isScanning: Boolean,
    onOpenAiEngine: () -> Unit,
    onStartScan: () -> Unit
) {
    val colors = EditorialTheme.colors
    val aiActive = cloudConfig.isReady
    val aiPillLabel = if (aiActive) cloudConfig.activeProviderShortName else "AI 引擎"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "拾光分类",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.ink
            )
            if (totalCount > 0) {
                Text(
                    text = "已索引 $totalCount 张照片",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Always-visible AI Engine status capsule pill
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (aiActive) colors.success.copy(alpha = 0.45f) else colors.border),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenAiEngine)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (aiActive) colors.success else colors.muted.copy(alpha = 0.45f))
                    )
                    Text(
                        text = aiPillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink,
                        maxLines = 1
                    )
                }
            }

            // Circular Scan Icon Button
            Surface(
                color = colors.card,
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isScanning, onClick = onStartScan)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "扫描相册",
                            tint = colors.ink,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSchemeCFeed(
    isTablet: Boolean,
    pendingInboxPhotos: List<PhotoEntity>,
    aiClusterProposals: List<CloudClusterProposal>,
    isClusteringProposals: Boolean,
    allPhotos: List<PhotoEntity>,
    visibleCards: List<MainCategoryCardModel>,
    hiddenEmptyCount: Int,
    selectedMainCategory: String?,
    totalCount: Int,
    pendingSyncCount: Int,
    hasActiveSyncHistory: Boolean,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onConfirmPendingPhoto: (Long) -> Unit,
    onConfirmAllPending: () -> Unit,
    onReassignPendingPhoto: (PhotoEntity) -> Unit,
    onRunAiAutoCluster: () -> Unit,
    onAcceptClusterProposal: (CloudClusterProposal) -> Unit,
    onDismissClusterProposal: (String) -> Unit,
    onOpenCreateCategory: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSelectMainCategory: (String?) -> Unit,
    onSyncAll: () -> Unit,
    onUndoLatestSync: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = EditorialTheme.colors
    val photosById = remember(allPhotos) { allPhotos.associateBy { it.mediaId } }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = if (isTablet) 0.dp else 18.dp,
            end = if (isTablet) 0.dp else 18.dp,
            top = 4.dp,
            bottom = if (isTablet) 24.dp else 108.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: Pending Triage Inbox (待整理收件箱)
        if (totalCount == 0) {
            item(key = "empty_library_onboarding") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "相册尚未建立索引",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                        Text(
                            text = "端侧 OCR 与视觉分类完全在本地运行，扫描只建立虚拟索引，绝不擅自移动原图。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                        Button(
                            onClick = onStartScan,
                            enabled = !isScanning,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("开始扫描相册")
                        }
                    }
                }
            }
        } else if (pendingInboxPhotos.isNotEmpty()) {
            item(key = "triage_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "待整理收件箱 · ${pendingInboxPhotos.size} 张",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink
                    )
                    Surface(
                        color = colors.accentSoft,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onConfirmAllPending)
                    ) {
                        Text(
                            text = "全部一键采纳",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            item(key = "triage_cards") {
                if (isTablet) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(pendingInboxPhotos.take(12), key = { it.mediaId }) { photo ->
                            FeaturedTriageCard(
                                photo = photo,
                                pageBadge = null,
                                imageHeight = 156.dp,
                                onOpenPhoto = { onOpenPhoto(photo) },
                                onConfirm = { onConfirmPendingPhoto(photo.mediaId) },
                                onReassign = { onReassignPendingPhoto(photo) },
                                modifier = Modifier.width(280.dp)
                            )
                        }
                    }
                } else {
                    val pagerItems = remember(pendingInboxPhotos) { pendingInboxPhotos.take(30) }
                    val pagerState = rememberPagerState(pageCount = { pagerItems.size })
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val photo = pagerItems[page]
                        FeaturedTriageCard(
                            photo = photo,
                            pageBadge = "${page + 1} / ${pendingInboxPhotos.size}",
                            imageHeight = 204.dp,
                            onOpenPhoto = { onOpenPhoto(photo) },
                            onConfirm = { onConfirmPendingPhoto(photo.mediaId) },
                            onReassign = { onReassignPendingPhoto(photo) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // AI Auto-Cluster New Category Proposal Action
            item(key = "ai_cluster_action") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !isClusteringProposals && !isScanning, onClick = onRunAiAutoCluster)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = colors.accentSoft,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isClusteringProposals) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isClusteringProposals) "AI 正在聚类分析待整理照片..." else "让 AI 自动聚类提议新分类",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink
                            )
                            Text(
                                text = "打包最多 16 张非隐私图生成 4×4 拼图，发现新相册主题",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else {
            // Gracefully collapsed compact completion card when 0 pending remain
            item(key = "triage_completed_compact") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "待整理收件箱已清空",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink
                            )
                            Text(
                                text = "全部 $totalCount 张照片已归档至下方相册",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                        }
                        if (pendingSyncCount > 0) {
                            Surface(
                                color = colors.accentSoft,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !isScanning, onClick = onSyncAll)
                            ) {
                                Text(
                                    text = "同步系统相册",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Confirmable AI Cluster Proposal Cards (if any returned)
        if (aiClusterProposals.isNotEmpty()) {
            items(aiClusterProposals, key = { it.proposalId }) { proposal ->
                AiClusterProposalCard(
                    proposal = proposal,
                    matchedPhotos = proposal.mediaIds.mapNotNull { photosById[it] },
                    onAccept = { onAcceptClusterProposal(proposal) },
                    onDismiss = { onDismissClusterProposal(proposal.proposalId) }
                )
            }
        }

        // Section 2: Organized Dynamic Live Albums (已整理相册)
        item(key = "organized_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已整理相册",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hiddenEmptyCount > 0) {
                        Surface(
                            color = colors.softSurface,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenManageCategories)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = colors.muted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "隐藏空分类 ($hiddenEmptyCount)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted
                                )
                            }
                        }
                    }
                    Surface(
                        color = colors.card,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenCreateCategory)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "新建分类",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.ink,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Compact sync strip when user has virtual photos or active sync history
        if (pendingSyncCount > 0 || hasActiveSyncHistory) {
            item(key = "sync_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pendingSyncCount > 0) {
                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isScanning, onClick = onSyncAll)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Outlined.FolderCopy,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "同步系统相册 ($pendingSyncCount)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.ink
                                )
                            }
                        }
                    }
                    if (hasActiveSyncHistory) {
                        Surface(
                            color = colors.softSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isScanning, onClick = onUndoLatestSync)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Undo,
                                    contentDescription = "撤销同步",
                                    tint = colors.muted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "撤销",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.muted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (visibleCards.isEmpty()) {
            item(key = "no_non_empty_albums") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "暂无包含照片的分类，扫描后将自动按实际内容展示相册（空分类自动隐藏）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(visibleCards, key = { it.mainCategory }) { card ->
                SchemeCAlbumRowCard(
                    model = card,
                    selected = isTablet && card.mainCategory == selectedMainCategory,
                    onClick = { onSelectMainCategory(card.mainCategory) }
                )
            }
        }
    }
}

@Composable
private fun FeaturedTriageCard(
    photo: PhotoEntity,
    pageBadge: String?,
    imageHeight: androidx.compose.ui.unit.Dp,
    onOpenPhoto: () -> Unit,
    onConfirm: () -> Unit,
    onReassign: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
    }
    val sourceBadge = remember(photo.classificationSource) {
        TriageEngine.sourceBadgeLabel(photo.classificationSource)
    }
    val reasonText = remember(photo.classificationReason, photo.imageLabels) {
        TriageEngine.conciseReason(photo)
    }

    Surface(
        color = colors.card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Photo preview with floating dark translucent badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imageHeight)
                    .background(colors.softSurface)
                    .clickable(onClick = onOpenPhoto)
            ) {
                AsyncImage(
                    model = imgModel,
                    contentDescription = photo.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left floating dark badge
                Surface(
                    color = Color(0xBF151517),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = sourceBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Top-right page badge + privacy lock indicator
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (photo.isPrivateLocalOnly) {
                        Surface(
                            color = Color(0xBF151517),
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "隐私保护",
                                tint = Color(0xFFF5D08A),
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(13.dp)
                            )
                        }
                    }
                    if (!pageBadge.isNullOrBlank()) {
                        Surface(
                            color = Color(0xBF151517),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = pageBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Proposed destination + concise reason + pill action buttons
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "归入：${photo.mainCategory}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (photo.subCategory != photo.mainCategory) {
                            Surface(
                                color = colors.softSurface,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = photo.subCategory,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = reasonText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.1f)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("采纳", fontWeight = FontWeight.Medium)
                    }
                    OutlinedButton(
                        onClick = onReassign,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("改类", color = colors.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiClusterProposalCard(
    proposal: CloudClusterProposal,
    matchedPhotos: List<PhotoEntity>,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "建议新建分类：${proposal.categoryName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink
                    )
                    Text(
                        text = "${proposal.description} · 匹配 ${proposal.mediaIds.size} 张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (matchedPhotos.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchedPhotos.take(6), key = { it.mediaId }) { photo ->
                        val imgModel: Any = remember(photo.filePath, photo.contentUri) {
                            File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
                        }
                        AsyncImage(
                            model = imgModel,
                            contentDescription = photo.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.softSurface)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Text("建类并归档")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(0.8f)
                ) {
                    Text("忽略", color = colors.muted)
                }
            }
        }
    }
}

@Composable
private fun SchemeCAlbumRowCard(
    model: MainCategoryCardModel,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    val coverPhoto = model.previewPhotos.firstOrNull()
    val imgModel: Any? = remember(coverPhoto?.filePath, coverPhoto?.contentUri) {
        coverPhoto?.let { File(it.filePath).takeIf { f -> f.exists() } ?: it.contentUri }
    }

    Surface(
        color = if (selected) colors.accentSoft else colors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.accent else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 44dp rounded photo cover thumbnail
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.softSurface),
                contentAlignment = Alignment.Center
            ) {
                if (imgModel != null) {
                    AsyncImage(
                        model = imgModel,
                        contentDescription = model.mainCategory,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Album title + count & pending sync subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = model.mainCategory,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${model.totalCount} 张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                    if (model.pendingSyncCount > 0) {
                        Text(
                            text = "· 待同步 ${model.pendingSyncCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ScanProgressBanner(progress: ScanProgress) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = progress.phase,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink
                )
                if (progress.total > 0) {
                    Text(
                        text = "${(progress.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent
                    )
                }
            }
            if (progress.total > 0) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = colors.accent,
                    trackColor = colors.softSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            } else {
                LinearProgressIndicator(
                    color = colors.accent,
                    trackColor = colors.softSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
            if (progress.currentFileName.isNotBlank()) {
                Text(
                    text = progress.currentFileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AlbumDetailPane(
    mainCategory: String,
    subDefinitions: List<CategoryDefinitionEntity>,
    allPhotosInMain: List<PhotoEntity>,
    filteredPhotos: List<PhotoEntity>,
    selectedSubCategory: String?,
    showBackButton: Boolean,
    isTablet: Boolean,
    onBack: () -> Unit,
    onSelectSubCategory: (String?) -> Unit,
    onSyncCategory: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val colors = EditorialTheme.colors
    val subCounts = remember(allPhotosInMain) {
        allPhotosInMain.groupingBy { it.subCategory }.eachCount()
    }
    val subNames = remember(subDefinitions, subCounts) {
        val defined = subDefinitions.map { it.subCategory }
        (defined + subCounts.keys).distinct().filter { (subCounts[it] ?: 0) > 0 }
    }
    val pendingInThisMain = remember(allPhotosInMain) {
        allPhotosInMain.count { it.syncStatus == SyncStatus.VIRTUAL }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isTablet) colors.card else colors.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = colors.ink)
                    }
                }
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = mainCategory,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Pictures/拾光分类/$mainCategory · ${allPhotosInMain.size} 张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pendingInThisMain > 0) {
                Surface(
                    color = colors.accent,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onSyncCategory)
                ) {
                    Text(
                        text = "同步系统相册 ($pendingInThisMain)",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onAccent,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Subcategory / tag filter chips
        if (subNames.size > 1 || (subNames.size == 1 && subNames.first() != mainCategory)) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    val allSelected = selectedSubCategory == null
                    FilterChip(
                        selected = allSelected,
                        onClick = { onSelectSubCategory(null) },
                        label = { Text("全部 (${allPhotosInMain.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.card,
                            labelColor = colors.ink,
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.accent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = allSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.accent
                        )
                    )
                }
                items(subNames, key = { it }) { sub ->
                    val cnt = subCounts[sub] ?: 0
                    val isSelected = selectedSubCategory == sub
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectSubCategory(if (isSelected) null else sub) },
                        label = { Text("$sub ($cnt)") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.card,
                            labelColor = colors.ink,
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.accent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.accent
                        )
                    )
                }
            }
        }

        if (filteredPhotos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "该分类下暂无照片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted
                )
            }
        } else {
            LazyVerticalGrid(
                columns = if (isTablet) GridCells.Adaptive(minSize = 132.dp) else GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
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
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.softSurface)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = imgModel,
            contentDescription = photo.fileName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (photo.isPrivateLocalOnly) {
                Surface(
                    color = Color(0xB8141416),
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = "隐私保护",
                        tint = Color(0xFFF5D08A),
                        modifier = Modifier
                            .padding(4.dp)
                            .size(12.dp)
                    )
                }
            }
            if (photo.syncStatus == SyncStatus.SYNCED) {
                Surface(
                    color = colors.success.copy(alpha = 0.88f),
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Outlined.CloudDone,
                        contentDescription = "已同步",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(12.dp)
                    )
                }
            }
        }
    }
}
