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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.photoorganizer.app.data.db.PhotoEntity
import com.photoorganizer.app.ui.WindowLayoutTier
import com.photoorganizer.app.ui.theme.EditorialTheme
import java.io.File

private val DEFAULT_SEARCH_SUGGESTIONS = listOf("发票", "猫咪", "咖啡", "攻略", "面经", "简历", "AI", "壁纸")

@Composable
fun SearchScreen(
    layoutTier: WindowLayoutTier,
    query: String,
    results: List<PhotoEntity>,
    totalIndexedCount: Int,
    visibleCategoryNames: List<String> = emptyList(),
    onQueryChange: (String) -> Unit,
    onOpenPhoto: (PhotoEntity) -> Unit
) {
    val colors = EditorialTheme.colors
    val quickChips = remember(visibleCategoryNames) {
        (visibleCategoryNames.take(4) + DEFAULT_SEARCH_SUGGESTIONS).distinct().take(8)
    }

    if (layoutTier.isTabletLandscape) {
        var selectedPhotoId by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(results) {
            if (results.isNotEmpty() && results.none { it.mediaId == selectedPhotoId }) {
                selectedPhotoId = results.first().mediaId
            } else if (results.isEmpty()) {
                selectedPhotoId = null
            }
        }
        val selectedPhoto = remember(selectedPhotoId, results) {
            results.firstOrNull { it.mediaId == selectedPhotoId } ?: results.firstOrNull()
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Left Pane: Search Input + Results List
            Column(
                modifier = Modifier
                    .width(340.dp)
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SearchHeaderAndInput(
                    query = query,
                    totalIndexedCount = totalIndexedCount,
                    quickChips = quickChips,
                    onQueryChange = onQueryChange
                )

                if (query.isBlank()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "输入中文或英文关键词，快速检索 OCR 文字与标签",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted
                        )
                    }
                } else if (results.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "未找到包含「$query」的照片",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted
                        )
                    }
                } else {
                    Text(
                        text = "共匹配 ${results.size} 张照片",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { it.mediaId }) { photo ->
                            SearchResultCard(
                                photo = photo,
                                query = query,
                                selected = selectedPhoto?.mediaId == photo.mediaId,
                                onClick = { selectedPhotoId = photo.mediaId }
                            )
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

            // Right Pane: Live Large Preview & OCR Details
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.card)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                if (selectedPhoto == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.muted.copy(alpha = 0.45f),
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = if (query.isBlank()) "在左侧输入关键词，右侧实时预览大图与识别文字" else "选择左侧结果以预览",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted
                        )
                    }
                } else {
                    SearchPreviewDetailPane(
                        photo = selectedPhoto,
                        onOpenFullScreen = { onOpenPhoto(selectedPhoto) }
                    )
                }
            }
        }
        return
    }

    // Phone Portrait & Tablet Portrait single-pane layout
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SearchHeaderAndInput(
            query = query,
            totalIndexedCount = totalIndexedCount,
            quickChips = quickChips,
            onQueryChange = onQueryChange
        )

        if (query.isBlank()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "输入任意中文或英文关键词，毫秒级本地定位截图与照片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted
                )
            }
        } else if (results.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "未找到包含「$query」的照片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted
                )
            }
        } else {
            Text(
                text = "共匹配 ${results.size} 张照片",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent
            )

            LazyVerticalGrid(
                columns = if (layoutTier.isTabletPortrait) GridCells.Fixed(2) else GridCells.Fixed(1),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 108.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results, key = { it.mediaId }) { photo ->
                    SearchResultCard(
                        photo = photo,
                        query = query,
                        selected = false,
                        onClick = { onOpenPhoto(photo) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchHeaderAndInput(
    query: String,
    totalIndexedCount: Int,
    quickChips: List<String>,
    onQueryChange: (String) -> Unit
) {
    val colors = EditorialTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("以文搜图", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
        Text(
            text = "端侧中文 OCR 全文索引（已索引 $totalIndexedCount 张）",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted
        )
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("输入图中文字或关键词...", color = colors.muted) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.muted) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Clear, contentDescription = "清除", tint = colors.muted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(999.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.card,
            unfocusedContainerColor = colors.card,
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            cursorColor = colors.accent
        ),
        modifier = Modifier.fillMaxWidth()
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(quickChips) { chip ->
            val isCurrent = query.equals(chip, ignoreCase = true)
            Surface(
                color = if (isCurrent) colors.accentSoft else colors.card,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (isCurrent) colors.accent else colors.border),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onQueryChange(chip) }
            ) {
                Text(
                    text = chip,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCurrent) colors.accent else colors.ink,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchPreviewDetailPane(
    photo: PhotoEntity,
    onOpenFullScreen: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF141518))
                .clickable(onClick = onOpenFullScreen),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imgModel,
                contentDescription = photo.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = photo.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subSuffix = if (photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory) {
                    " · #${photo.subCategory}"
                } else ""
                Text(
                    text = "${photo.mainCategory}$subSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accent
                )
            }
            Button(
                onClick = onOpenFullScreen,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Icon(Icons.Outlined.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("查看完整详情")
            }
        }

        if (photo.ocrText.isNotBlank()) {
            Surface(
                color = colors.softSurface.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("端侧识别文字 (OCR)", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                    Text(
                        text = photo.ocrText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    photo: PhotoEntity,
    query: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = EditorialTheme.colors
    val imgModel: Any = remember(photo.filePath, photo.contentUri) {
        File(photo.filePath).takeIf { it.exists() } ?: photo.contentUri
    }
    val snippet = remember(photo.ocrText, query) {
        buildOcrSnippet(photo.ocrText, query)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.accentSoft else colors.card,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.accent else colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = imgModel,
                contentDescription = photo.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.softSurface)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = colors.accentSoft,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = photo.mainCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (photo.subCategory.isNotBlank() && photo.subCategory != photo.mainCategory) {
                        Text(
                            text = "#${photo.subCategory}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = photo.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun buildOcrSnippet(ocrText: String, query: String): String {
    if (ocrText.isBlank()) return ""
    val clean = ocrText.replace('\n', ' ').trim()
    val idx = clean.indexOf(query.trim(), ignoreCase = true)
    if (idx < 0) return clean.take(90)
    val start = maxOf(0, idx - 18)
    val end = minOf(clean.length, idx + query.length + 55)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < clean.length) "…" else ""
    return "$prefix${clean.substring(start, end)}$suffix"
}
