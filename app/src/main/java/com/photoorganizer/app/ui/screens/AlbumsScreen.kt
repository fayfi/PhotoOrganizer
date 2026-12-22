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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.data.db.SyncStatus
import com.photoorganizer.app.domain.classifier.DynamicSubTagAggregator
import com.photoorganizer.app.domain.cloud.CloudClusterProposal
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.scanner.ScanProgress
import com.photoorganizer.app.domain.triage.TriageEngine
import com.photoorganizer.app.ui.MainCategoryCardModel
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    layoutTier: WindowLayoutTier,
    visibleCards: List<MainCategoryCardModel>,
    hiddenEmptyCount: Int,
    pendingInboxPhotos: List<PhotoEntity>,
    aiClusterProposals: List<CloudClusterProposal>,
    isClusteringProposals: Boolean,
    selectedMainCategory: String?,
    selectedSubCategory: String?,
    selectedPhotos: List<PhotoEntity>,
    allPhotos: List<PhotoEntity>,
    totalCount: Int,
    confirmedPendingSyncCount: Int,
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
    onSyncConfirmed: () -> Unit,
    onSyncCategory: (String) -> Unit,
    onRenameMainCategory: (String, String) -> Unit,
    onDeleteMainCategory: (String) -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val colors = EditorialTheme.colors

    // Phone Portrait (<560dp) & Tablet Portrait (560..839dp): Single-Pane Album Detail view
    if (!layoutTier.isTabletLandscape && selectedMainCategory != null) {
        val allInMain = remember(selectedMainCategory, allPhotos) {
            allPhotos.filter { it.mainCategory == selectedMainCategory }
        }
        AlbumDetailPane(
            mainCategory = selectedMainCategory,
            allPhotosInMain = allInMain,
            filteredPhotos = selectedPhotos,
            selectedSubCategory = selectedSubCategory,
            showBackButton = true,
            gridColumns = if (layoutTier.isTabletPortrait) 4 else 3,
            useCardBackground = false,
            onBack = { onSelectMainCategory(null) },
            onSelectSubCategory = onSelectSubCategory,
            onSyncCategory = { onSyncCategory(selectedMainCategory) },
            onRenameCategory = { newName -> onRenameMainCategory(selectedMainCategory, newName) },
            onDeleteCategory = { onDeleteMainCategory(selectedMainCategory) },
            onOpenPhoto = onOpenPhoto
        )
        return
    }

    // Tablet Landscape (>= 840dp): 3-Zone Master-Detail (Rail is in MainScreen; Middle 280dp + Right Canvas)
    if (layoutTier.isTabletLandscape) {
        var reviewingInboxPhotoId by remember { mutableStateOf<Long?>(null) }

        // Keep reviewingInboxPhotoId aligned with the live pending queue
        LaunchedEffect(pendingInboxPhotos) {
            if (reviewingInboxPhotoId != null) {
                if (pendingInboxPhotos.isEmpty()) {
                    reviewingInboxPhotoId = null
                } else if (pendingInboxPhotos.none { it.mediaId == reviewingInboxPhotoId }) {
                    reviewingInboxPhotoId = pendingInboxPhotos.first().mediaId
                }
            }
        }

        val activeMainForLandscape = selectedMainCategory ?: visibleCards.firstOrNull()?.mainCategory
        val reviewingPhoto = remember(reviewingInboxPhotoId, pendingInboxPhotos) {
            reviewingInboxPhotoId?.let { id -> pendingInboxPhotos.firstOrNull { it.mediaId == id } }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Middle Master Column (~280dp)
            Column(
                modifier = Modifier
                    .width(284.dp)
                    .fillMaxHeight()
                    .background(colors.background)
            ) {
                HomeTopBar(
                    totalCount = totalCount,
                    cloudConfig = cloudConfig,
                    isScanning = scanProgress.isScanning,
                    compactForRailMaster = true,
                    onOpenAiEngine = onOpenAiEngine,
                    onStartScan = onStartScan
                )

                if (scanProgress.isScanning) {
                    ScanProgressBanner(progress = scanProgress, horizontalPadding = 14.dp)
                }

                PullToRefreshBox(
                    isRefreshing = scanProgress.isScanning,
                    onRefresh = onStartScan,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LandscapeMasterFeed(
                        pendingInboxPhotos = pendingInboxPhotos,
                        reviewingPhotoId = reviewingPhoto?.mediaId,
                        aiClusterProposals = aiClusterProposals,
                        isClusteringProposals = isClusteringProposals,
                        allPhotos = allPhotos,
                        visibleCards = visibleCards,
                        hiddenEmptyCount = hiddenEmptyCount,
                        selectedMainCategory = if (reviewingPhoto == null) activeMainForLandscape else null,
                        totalCount = totalCount,
                        confirmedPendingSyncCount = confirmedPendingSyncCount,
                        isScanning = scanProgress.isScanning,
                        onStartScan = onStartScan,
                        onSelectInboxPhoto = { photo -> reviewingInboxPhotoId = photo.mediaId },
                        onConfirmAllPending = onConfirmAllPending,
                        onRunAiAutoCluster = onRunAiAutoCluster,
                        onAcceptClusterProposal = onAcceptClusterProposal,
                        onDismissClusterProposal = onDismissClusterProposal,
                        onSyncConfirmed = onSyncConfirmed,
                        onOpenCreateCategory = onOpenCreateCategory,
                        onOpenManageCategories = onOpenManageCategories,
                        onSelectMainCategory = { main ->
                            reviewingInboxPhotoId = null
                            onSelectMainCategory(main)
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(colors.border)
            )

            // Right Detail Canvas (remaining ~614dp on 960dp landscape)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.card)
            ) {
                when {
                    reviewingPhoto != null -> {
                        val currentIndex = pendingInboxPhotos.indexOfFirst { it.mediaId == reviewingPhoto.mediaId }
                            .coerceAtLeast(0)
                        LandscapeInboxTriageReviewPane(
                            photo = reviewingPhoto,
                            currentIndex = currentIndex,
                            totalPending = pendingInboxPhotos.size,
                            onConfirmAndNext = {
                                val nextId = pendingInboxPhotos.getOrNull(currentIndex + 1)?.mediaId
                                    ?: pendingInboxPhotos.firstOrNull { it.mediaId != reviewingPhoto.mediaId }?.mediaId
                                onConfirmPendingPhoto(reviewingPhoto.mediaId)
                                reviewingInboxPhotoId = nextId
                            },
                            onReassign = { onReassignPendingPhoto(reviewingPhoto) },
                            onOpenFullPhoto = { onOpenPhoto(reviewingPhoto) },
                            onBackToAlbums = { reviewingInboxPhotoId = null }
                        )
                    }

                    activeMainForLandscape == null -> {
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
                                    tint = colors.muted.copy(alpha = 0.50f),
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "下拉或点击刷新图标，开始智能整理相册",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.muted
                                )
                            }
                        }
                    }

                    else -> {
                        val allInMain = remember(activeMainForLandscape, allPhotos) {
                            allPhotos.filter { it.mainCategory == activeMainForLandscape }
                        }
                        val photosForRightPane = remember(activeMainForLandscape, selectedSubCategory, allInMain) {
                            if (selectedSubCategory == null) allInMain
                            else allInMain.filter { it.subCategory == selectedSubCategory }
                        }
                        AlbumDetailPane(
                            mainCategory = activeMainForLandscape,
                            allPhotosInMain = allInMain,
                            filteredPhotos = photosForRightPane,
                            selectedSubCategory = selectedSubCategory,
                            showBackButton = false,
                            gridColumns = 4,
                            useCardBackground = true,
                            onBack = {},
                            onSelectSubCategory = onSelectSubCategory,
                            onSyncCategory = { onSyncCategory(activeMainForLandscape) },
                            onRenameCategory = { newName -> onRenameMainCategory(activeMainForLandscape, newName) },
                            onDeleteCategory = { onDeleteMainCategory(activeMainForLandscape) },
                            onOpenPhoto = onOpenPhoto
                        )
                    }
                }
            }
        }
        return
    }

    // Phone Portrait (<560dp) & 8.8" Tablet Portrait (560dp..839dp): Single-Pane Scheme C + Pull-to-Refresh
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        HomeTopBar(
            totalCount = totalCount,
            cloudConfig = cloudConfig,
            isScanning = scanProgress.isScanning,
            compactForRailMaster = false,
            onOpenAiEngine = onOpenAiEngine,
            onStartScan = onStartScan
        )

        if (scanProgress.isScanning) {
            ScanProgressBanner(progress = scanProgress, horizontalPadding = 18.dp)
        }

        PullToRefreshBox(
            isRefreshing = scanProgress.isScanning,
            onRefresh = onStartScan,
            modifier = Modifier.fillMaxSize()
        ) {
            PortraitSchemeCFeed(
                isTabletPortrait = layoutTier.isTabletPortrait,
                pendingInboxPhotos = pendingInboxPhotos,
                aiClusterProposals = aiClusterProposals,
                isClusteringProposals = isClusteringProposals,
                allPhotos = allPhotos,
                visibleCards = visibleCards,
                hiddenEmptyCount = hiddenEmptyCount,
                totalCount = totalCount,
                confirmedPendingSyncCount = confirmedPendingSyncCount,
                isScanning = scanProgress.isScanning,
                onStartScan = onStartScan,
                onConfirmPendingPhoto = onConfirmPendingPhoto,
                onConfirmAllPending = onConfirmAllPending,
                onReassignPendingPhoto = onReassignPendingPhoto,
                onRunAiAutoCluster = onRunAiAutoCluster,
                onAcceptClusterProposal = onAcceptClusterProposal,
                onDismissClusterProposal = onDismissClusterProposal,
                onSyncConfirmed = onSyncConfirmed,
                onOpenCreateCategory = onOpenCreateCategory,
                onOpenManageCategories = onOpenManageCategories,
                onSelectMainCategory = onSelectMainCategory,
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
    compactForRailMaster: Boolean,
    onOpenAiEngine: () -> Unit,
    onStartScan: () -> Unit
) {
    val colors = EditorialTheme.colors
    val aiActive = cloudConfig.isReady
    val aiPillLabel = when {
        compactForRailMaster && aiActive -> "AI"
        compactForRailMaster -> "AI"
        aiActive -> cloudConfig.activeProviderShortName
        else -> "AI 引擎"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compactForRailMaster) 14.dp else 18.dp,
                vertical = if (compactForRailMaster) 12.dp else 14.dp
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "拾光分类",
                    style = if (compactForRailMaster) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    color = colors.ink,
                    maxLines = 1
                )
                if (totalCount > 0) {
                    Text(
                        text = "已索引 $totalCount 张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Minimal icon-only refresh button (no bulky text pill)
            Surface(
                color = colors.card,
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isScanning, onClick = onStartScan)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "刷新扫描",
                            tint = colors.ink,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Compact AI status capsule pill
            Surface(
                color = colors.card,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (aiActive) colors.success.copy(alpha = 0.45f) else colors.border),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenAiEngine)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (compactForRailMaster) 10.dp else 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
        }
    }
}

/**
 * Solution 3 integrated sync strip rendered right below Pending Triage Inbox
 * whenever there are confirmed photos not yet written to system albums.
 */
@Composable
private fun Solution3ConfirmedSyncStrip(
    confirmedPendingSyncCount: Int,
    enabled: Boolean,
    onSyncConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (confirmedPendingSyncCount <= 0) return
    val colors = EditorialTheme.colors
    Surface(
        color = colors.accentSoft,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onSyncConfirmed)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderCopy,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "已确认 $confirmedPendingSyncCount 张新图 · 写入系统相册 ›",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PortraitSchemeCFeed(
    isTabletPortrait: Boolean,
    pendingInboxPhotos: List<PhotoEntity>,
    aiClusterProposals: List<CloudClusterProposal>,
    isClusteringProposals: Boolean,
    allPhotos: List<PhotoEntity>,
    visibleCards: List<MainCategoryCardModel>,
    hiddenEmptyCount: Int,
    totalCount: Int,
    confirmedPendingSyncCount: Int,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onConfirmPendingPhoto: (Long) -> Unit,
    onConfirmAllPending: () -> Unit,
    onReassignPendingPhoto: (PhotoEntity) -> Unit,
    onRunAiAutoCluster: () -> Unit,
    onAcceptClusterProposal: (CloudClusterProposal) -> Unit,
    onDismissClusterProposal: (String) -> Unit,
    onSyncConfirmed: () -> Unit,
    onOpenCreateCategory: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSelectMainCategory: (String?) -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = EditorialTheme.colors
    val photosById = remember(allPhotos) { allPhotos.associateBy { it.mediaId } }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 4.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: Pending Triage Inbox
        if (totalCount == 0) {
            item(key = "empty_library_onboarding") {
                EmptyLibraryOnboardingCard(isScanning = isScanning, onStartScan = onStartScan)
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
                if (isTabletPortrait) {
                    // 8.8" Tablet Portrait (600dp): crisp 2-column Pending Triage Inbox cards (2 per pager page)
                    val pairs = remember(pendingInboxPhotos) { pendingInboxPhotos.take(30).chunked(2) }
                    val pagerState = rememberPagerState(pageCount = { pairs.size })
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { pageIdx ->
                        val pair = pairs[pageIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEachIndexed { localIdx, photo ->
                                val globalIdx = pageIdx * 2 + localIdx + 1
                                FeaturedTriageCard(
                                    photo = photo,
                                    pageBadge = "$globalIdx / ${pendingInboxPhotos.size}",
                                    imageHeight = 166.dp,
                                    onOpenPhoto = { onOpenPhoto(photo) },
                                    onConfirm = { onConfirmPendingPhoto(photo.mediaId) },
                                    onReassign = { onReassignPendingPhoto(photo) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    // Phone Portrait (<560dp): single card HorizontalPager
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
                            imageHeight = 200.dp,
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
                AiAutoClusterBanner(
                    isClusteringProposals = isClusteringProposals,
                    isScanning = isScanning,
                    compact = false,
                    onClick = onRunAiAutoCluster
                )
            }
        } else {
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
                    }
                }
            }
        }

        // Solution 3: Integrated confirmed-sync strip right below Pending Triage Inbox
        if (confirmedPendingSyncCount > 0) {
            item(key = "solution3_sync_strip") {
                Solution3ConfirmedSyncStrip(
                    confirmedPendingSyncCount = confirmedPendingSyncCount,
                    enabled = !isScanning,
                    onSyncConfirmed = onSyncConfirmed
                )
            }
        }

        // Confirmable AI Cluster Proposal Cards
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

        // Section 2: Organized Dynamic Live Albums
        item(key = "organized_header") {
            OrganizedAlbumsHeaderRow(
                hiddenEmptyCount = hiddenEmptyCount,
                compact = false,
                onOpenManageCategories = onOpenManageCategories,
                onOpenCreateCategory = onOpenCreateCategory
            )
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
                        text = "暂无包含照片的分类，下拉刷新扫描后将按实际内容自动展示相册。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (isTabletPortrait) {
            // 8.8" Tablet Portrait (600dp): crisp 2-column Organized Album cards
            val rows = visibleCards.chunked(2)
            items(rows, key = { row -> row.joinToString("|") { it.mainCategory } }) { rowCards ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowCards.forEach { card ->
                        SchemeCAlbumRowCard(
                            model = card,
                            selected = false,
                            compact = false,
                            onClick = { onSelectMainCategory(card.mainCategory) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowCards.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(visibleCards, key = { it.mainCategory }) { card ->
                SchemeCAlbumRowCard(
                    model = card,
                    selected = false,
                    compact = false,
                    onClick = { onSelectMainCategory(card.mainCategory) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LandscapeMasterFeed(
    pendingInboxPhotos: List<PhotoEntity>,
    reviewingPhotoId: Long?,
    aiClusterProposals: List<CloudClusterProposal>,
    isClusteringProposals: Boolean,
    allPhotos: List<PhotoEntity>,
    visibleCards: List<MainCategoryCardModel>,
    hiddenEmptyCount: Int,
    selectedMainCategory: String?,
    totalCount: Int,
    confirmedPendingSyncCount: Int,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onSelectInboxPhoto: (PhotoEntity) -> Unit,
    onConfirmAllPending: () -> Unit,
    onRunAiAutoCluster: () -> Unit,
    onAcceptClusterProposal: (CloudClusterProposal) -> Unit,
    onDismissClusterProposal: (String) -> Unit,
    onSyncConfirmed: () -> Unit,
    onOpenCreateCategory: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSelectMainCategory: (String?) -> Unit
) {
    val colors = EditorialTheme.colors
    val photosById = remember(allPhotos) { allPhotos.associateBy { it.mediaId } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Pending Triage Inbox
        if (totalCount == 0) {
            item(key = "landscape_empty") {
                EmptyLibraryOnboardingCard(isScanning = isScanning, onStartScan = onStartScan)
            }
        } else if (pendingInboxPhotos.isNotEmpty()) {
            item(key = "landscape_inbox_card") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (reviewingPhotoId != null) 1.5.dp else 1.dp,
                        color = if (reviewingPhotoId != null) colors.accent else colors.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "待整理收件箱 · ${pendingInboxPhotos.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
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
                                    text = "全部采纳",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Compact thumbnail queue — tapping any item opens Large Inbox Triage Review on Right Canvas
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(pendingInboxPhotos.take(16), key = { it.mediaId }) { photo ->
                                val isSelected = reviewingPhotoId == photo.mediaId
                                val imgModel: Any = remember(photo.filePath, photo.contentUri) {
                                    File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.accent else colors.border
                                    ),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { onSelectInboxPhoto(photo) }
                                ) {
                                    AsyncImage(
                                        model = imgModel,
                                        contentDescription = photo.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.softSurface.copy(alpha = 0.7f))
                                .clickable { onSelectInboxPhoto(pendingInboxPhotos.first()) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "点击缩略图在右侧大图审核",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            item(key = "landscape_ai_cluster") {
                AiAutoClusterBanner(
                    isClusteringProposals = isClusteringProposals,
                    isScanning = isScanning,
                    compact = true,
                    onClick = onRunAiAutoCluster
                )
            }
        } else {
            item(key = "landscape_inbox_done") {
                Surface(
                    color = colors.card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "收件箱已清空 · $totalCount 张已归档",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Solution 3 integrated sync step right below Inbox
        if (confirmedPendingSyncCount > 0) {
            item(key = "landscape_solution3_sync") {
                Solution3ConfirmedSyncStrip(
                    confirmedPendingSyncCount = confirmedPendingSyncCount,
                    enabled = !isScanning,
                    onSyncConfirmed = onSyncConfirmed
                )
            }
        }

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

        item(key = "landscape_albums_header") {
            OrganizedAlbumsHeaderRow(
                hiddenEmptyCount = hiddenEmptyCount,
                compact = true,
                onOpenManageCategories = onOpenManageCategories,
                onOpenCreateCategory = onOpenCreateCategory
            )
        }

        items(visibleCards, key = { it.mainCategory }) { card ->
            SchemeCAlbumRowCard(
                model = card,
                selected = card.mainCategory == selectedMainCategory,
                compact = true,
                onClick = { onSelectMainCategory(card.mainCategory) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Large Inbox Triage Review Canvas shown in the Right Detail Pane on Tablet Landscape (>= 840dp).
 */
@Composable
private fun LandscapeInboxTriageReviewPane(
    photo: PhotoEntity,
    currentIndex: Int,
    totalPending: Int,
    onConfirmAndNext: () -> Unit,
    onReassign: () -> Unit,
    onOpenFullPhoto: () -> Unit,
    onBackToAlbums: () -> Unit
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
    val confPct = (photo.confidence * 100).toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = colors.softSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBackToAlbums)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回相册视图",
                            tint = colors.ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "收件箱大图审核",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink
                    )
                    Text(
                        text = "第 ${currentIndex + 1} / $totalPending 张待确认",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
            }

            Surface(
                color = colors.softSurface,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "$sourceBadge · $confPct%",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Large Photo Preview on Left
            Box(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141518))
                    .clickable(onClick = onOpenFullPhoto),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = imgModel,
                    contentDescription = photo.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (photo.isPrivateLocalOnly) {
                    Surface(
                        color = Color(0xBF151517),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = Color(0xFFF5D08A),
                                modifier = Modifier.size(14.dp)
                            )
                            Text("仅本地隐私保护", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            // AI Suggestion Card on Right
            Surface(
                color = colors.background,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "AI 分类建议",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = photo.mainCategory,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.ink
                            )
                            if (photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory) {
                                Surface(
                                    color = colors.accentSoft,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "#${photo.subCategory}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("归类依据 · 置信度 $confPct%", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                                Text(reasonText, style = MaterialTheme.typography.bodySmall, color = colors.ink)
                            }
                        }

                        if (photo.ocrText.isNotBlank()) {
                            Surface(
                                color = colors.card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("识别文字 (OCR)", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                                    Text(
                                        text = photo.ocrText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.ink,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (photo.imageLabels.isNotBlank()) {
                            Text(
                                text = "视觉标签：${photo.imageLabels}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConfirmAndNext,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("采纳并看下一张", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onReassign,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = colors.ink, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("改分类", color = colors.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryOnboardingCard(
    isScanning: Boolean,
    onStartScan: () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(30.dp)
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

@Composable
private fun AiAutoClusterBanner(
    isClusteringProposals: Boolean,
    isScanning: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isClusteringProposals && !isScanning, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 11.dp else 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = colors.accentSoft,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.size(if (compact) 30.dp else 34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isClusteringProposals) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isClusteringProposals) "AI 正在聚类分析..." else "AI 聚类提议新分类",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact) {
                    Text(
                        text = "打包最多 16 张非隐私图生成 4×4 拼图，发现新相册主题",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun OrganizedAlbumsHeaderRow(
    hiddenEmptyCount: Int,
    compact: Boolean,
    onOpenManageCategories: () -> Unit,
    onOpenCreateCategory: () -> Unit
) {
    val colors = EditorialTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "已整理相册",
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (compact) "管理" else "隐藏空分类 ($hiddenEmptyCount)",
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
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (compact) "新建" else "新建分类",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.ink,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedTriageCard(
    photo: PhotoEntity,
    pageBadge: String?,
    imageHeight: Dp,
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
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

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

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = photo.mainCategory,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory) {
                            Surface(
                                color = colors.softSurface,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "#${photo.subCategory}",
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.1f)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("采纳", fontWeight = FontWeight.Medium)
                    }
                    OutlinedButton(
                        onClick = onReassign,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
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
            Column {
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
                                .size(50.dp)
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
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 9.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 40.dp else 44.dp)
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
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = model.mainCategory,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) colors.accent else colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${model.totalCount} 张",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1
                )
            }

            if (!compact) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ScanProgressBanner(
    progress: ScanProgress,
    horizontalPadding: Dp
) {
    val colors = EditorialTheme.colors
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = progress.phase,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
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

/**
 * Solution 3 pure Album Detail Gallery Pane:
 * - Pure header: bold 20sp album title + muted photo count + subtle circular `···` overflow menu
 *   (NO `扫描` or `同步到系统相册` pill buttons!)
 * - 100% dynamic data-driven sub-tag chips via DynamicSubTagAggregator (enlarged 14sp Medium, min 36dp height)
 * - Auto-hides chip row when 0 or 1 generic fallback tag
 */
@Composable
private fun AlbumDetailPane(
    mainCategory: String,
    allPhotosInMain: List<PhotoEntity>,
    filteredPhotos: List<PhotoEntity>,
    selectedSubCategory: String?,
    showBackButton: Boolean,
    gridColumns: Int,
    useCardBackground: Boolean,
    onBack: () -> Unit,
    onSelectSubCategory: (String?) -> Unit,
    onSyncCategory: () -> Unit,
    onRenameCategory: (String) -> Unit,
    onDeleteCategory: () -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val colors = EditorialTheme.colors
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val dynamicSubTags = remember(allPhotosInMain) {
        DynamicSubTagAggregator.aggregate(allPhotosInMain)
    }
    val showChipBar = remember(mainCategory, dynamicSubTags) {
        DynamicSubTagAggregator.shouldShowChipBar(mainCategory, dynamicSubTags)
    }
    val pendingInThisMain = remember(allPhotosInMain) {
        allPhotosInMain.count { it.syncStatus == SyncStatus.VIRTUAL }
    }

    // If the currently selected sub-tag disappeared (e.g. edited away), reset cleanly to "全部"
    LaunchedEffect(dynamicSubTags, selectedSubCategory) {
        if (selectedSubCategory != null && dynamicSubTags.none { it.tag == selectedSubCategory }) {
            onSelectSubCategory(null)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (useCardBackground) colors.card else colors.background)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 100% Pure Header: Bold 20sp album title + muted count + subtle circular `···` overflow menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (showBackButton) {
                    Surface(
                        color = colors.card,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                                tint = colors.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = mainCategory,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "${allPhotosInMain.size} 张",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

            // Subtle circular `···` overflow menu (rename, sync this album, delete category)
            Box {
                Surface(
                    color = if (useCardBackground) colors.background else colors.card,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { showOverflowMenu = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "更多操作",
                            tint = colors.ink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = colors.card
                ) {
                    DropdownMenuItem(
                        text = { Text("重命名相册", color = colors.ink) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Edit, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showOverflowMenu = false
                            showRenameDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (pendingInThisMain > 0) "同步此相册 ($pendingInThisMain 张)" else "此相册已全部同步",
                                color = if (pendingInThisMain > 0) colors.ink else colors.muted
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.FolderCopy, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        },
                        enabled = pendingInThisMain > 0,
                        onClick = {
                            showOverflowMenu = false
                            onSyncCategory()
                        }
                    )
                    HorizontalDivider(color = colors.border)
                    DropdownMenuItem(
                        text = { Text("删除此分类", color = colors.danger) },
                        leadingIcon = {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showOverflowMenu = false
                            showDeleteConfirm = true
                        }
                    )
                }
            }
        }

        // Enlarged 14sp dynamic data-driven sub-tag chips (auto-hidden when 0 or 1 generic fallback tag)
        if (showChipBar) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "__ALL__") {
                    EnlargedSubTagChip(
                        label = "全部 (${allPhotosInMain.size})",
                        selected = selectedSubCategory == null,
                        onClick = { onSelectSubCategory(null) }
                    )
                }
                items(dynamicSubTags, key = { it.tag }) { item ->
                    val isSelected = selectedSubCategory == item.tag
                    EnlargedSubTagChip(
                        label = "${item.tag} (${item.count})",
                        selected = isSelected,
                        onClick = { onSelectSubCategory(if (isSelected) null else item.tag) }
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
                columns = GridCells.Fixed(gridColumns),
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

    if (showRenameDialog) {
        var nameDraft by remember(mainCategory) { mutableStateOf(mainCategory) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colors.card,
            title = { Text("重命名相册", color = colors.ink) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("相册名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = nameDraft.isNotBlank() && nameDraft.trim() != mainCategory,
                    onClick = {
                        onRenameCategory(nameDraft.trim())
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.card,
            title = { Text("删除分类「$mainCategory」？", color = colors.ink) },
            text = {
                Text(
                    text = "仅移除分类规则，不会删除你手机中的任何照片原图。",
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteCategory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消", color = colors.muted)
                }
            }
        )
    }
}

/**
 * Enlarged, comfortable Sub-Category Filter Chip:
 * 14sp medium weight, min height 36dp, horizontal padding 14dp,
 * crisp dark ink active pill (#1E1C19 bg + #FFFFFF text) and warm white inactive pill.
 */
@Composable
private fun EnlargedSubTagChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    val activeBg = if (colors.isDark) colors.ink else Color(0xFF1E1C19)
    val activeText = if (colors.isDark) colors.background else Color.White
    val inactiveBg = if (colors.isDark) colors.softSurface else Color(0xFFFFFEFC)

    Surface(
        color = if (selected) activeBg else inactiveBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) activeBg else colors.border
        ),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) activeText else colors.ink,
                maxLines = 1
            )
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
