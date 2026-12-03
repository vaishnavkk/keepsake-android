package com.keepsake.gallery.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.snapshotFlow
import coil.imageLoader
import com.keepsake.gallery.ui.components.buildThumbnailRequest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.ui.components.EmptyGalleryState
import com.keepsake.gallery.ui.components.GalleryPermissionCard
import com.keepsake.gallery.ui.components.PhotoThumbnailTile
import com.keepsake.gallery.ui.state.KeepsakeUiState
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun GalleryScreen(
    uiState: KeepsakeUiState,
    topContentPadding: androidx.compose.ui.unit.Dp,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSelectFilterTag: (String) -> Unit,
    onToggleMemoriesOnly: () -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onPhotoClick: (PhotoItem, List<PhotoItem>) -> Unit,
    gridState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val filteredPhotos = remember(
        uiState.allPhotos,
        uiState.photoMetaById,
        uiState.activeFilterTag,
        uiState.memoriesOnlyEnabled,
    ) {
        uiState.filteredGalleryPhotos
    }
    val echoPool = remember(uiState.allPhotos, uiState.photoMetaById) {
        uiState.memoryEchoPool
    }
    val shuffledEchoPool = remember(echoPool) {
        if (echoPool.size > 1) echoPool.shuffled() else echoPool
    }
    var echoIndex by remember(shuffledEchoPool) { mutableIntStateOf(0) }
    LaunchedEffect(shuffledEchoPool) {
        if (shuffledEchoPool.size > 1) {
            while (true) {
                delay(2000L)
                echoIndex = (echoIndex + 1) % shuffledEchoPool.size
            }
        }
    }
    val memoryPhoto = shuffledEchoPool.getOrNull(echoIndex)
    val gridColumns = uiState.gridColumns
    val selectedFilters = uiState.selectedFilterByPhotoId
    val handleTileClick = remember(filteredPhotos, onPhotoClick) {
        { clicked: PhotoItem -> onPhotoClick(clicked, filteredPhotos) }
    }

    val context = LocalContext.current
    LaunchedEffect(gridState, filteredPhotos, gridColumns) {
        if (filteredPhotos.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val visible = gridState.layoutInfo.visibleItemsInfo
            val firstIdx = visible.firstOrNull()?.index ?: 0
            val lastIdx = visible.lastOrNull()?.index ?: 0
            firstIdx to lastIdx
        }
            .distinctUntilChanged()
            .collect { (firstGridIdx, lastGridIdx) ->
                // Offset non-photo header items (filter_bar / memory_echo / section_header) conservatively
                val headerOffset = if (memoryPhoto != null) 2 else 1
                val firstPhotoIdx = (firstGridIdx - headerOffset).coerceAtLeast(0)
                val lastPhotoIdx = (lastGridIdx - headerOffset).coerceAtLeast(0)
                val aheadStart = (lastPhotoIdx + 1).coerceAtMost(filteredPhotos.size)
                val aheadEnd = (lastPhotoIdx + 24).coerceAtMost(filteredPhotos.lastIndex)
                for (i in aheadStart..aheadEnd) {
                    context.imageLoader.enqueue(
                        buildThumbnailRequest(context, filteredPhotos[i], gridColumns)
                    )
                }
                val aboveStart = (firstPhotoIdx - 6).coerceAtLeast(0)
                val aboveEnd = (firstPhotoIdx - 1).coerceAtLeast(-1)
                for (i in aboveStart..aboveEnd) {
                    context.imageLoader.enqueue(
                        buildThumbnailRequest(context, filteredPhotos[i], gridColumns)
                    )
                }
            }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = uiState.quickDensityOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(top = topContentPadding),
            ) {
                QuickDensityPanel(
                    gridColumns = uiState.gridColumns,
                    onSetGridColumns = onSetGridColumns,
                )
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                top = if (uiState.quickDensityOpen) 0.dp else topContentPadding,
                bottom = bottomContentPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!uiState.hasMediaPermission) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "permission_gate") {
                GalleryPermissionCard(
                    onGrantPermission = onGrantPermission,
                    onOpenSettings = onOpenAppSettings,
                )
            }
            return@LazyVerticalGrid
        }

        if (uiState.isLoadingPhotos && uiState.allPhotos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = colors.goldAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            return@LazyVerticalGrid
        }

        if (uiState.allPhotos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty_device") {
                EmptyGalleryState(
                    title = "No photos on device yet",
                    subtitle = "Take a photo with the camera or add images to Pictures or Downloads to see them here.",
                )
            }
            return@LazyVerticalGrid
        }

        if (uiState.showTagFilterBar &&
            (!uiState.memoriesOnlyEnabled || !uiState.activeFilterTag.equals(KeepsakeUiState.FILTER_ALL, ignoreCase = true))
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "filter_bar") {
                TagFilterBar(
                    uiState = uiState,
                    onSelectTag = onSelectFilterTag,
                )
            }
        }

        if (memoryPhoto != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "memory_echo", contentType = { "memory_echo" }) {
                val handleRevisit = remember(memoryPhoto, shuffledEchoPool, onPhotoClick) {
                    { onPhotoClick(memoryPhoto, shuffledEchoPool) }
                }
                MemoryEchoCard(
                    photo = memoryPhoto,
                    onRevisitClick = handleRevisit,
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }, key = "section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (uiState.activeFilterTag.equals(KeepsakeUiState.FILTER_ALL, ignoreCase = true)) {
                        "Library"
                    } else {
                        uiState.activeFilterTag
                    },
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    letterSpacing = (-0.02).em,
                    color = colors.onSurface,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (uiState.memoriesOnlyEnabled) colors.primary else colors.surfaceHigh)
                        .clickable(onClick = onToggleMemoriesOnly)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (uiState.memoriesOnlyEnabled) "Memories Only" else "All Photos",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.04.em,
                        color = if (uiState.memoriesOnlyEnabled) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }

        if (filteredPhotos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty_filter") {
                EmptyGalleryState(
                    title = "No photos tagged \"${uiState.activeFilterTag}\"",
                    subtitle = "Open any photo in the lightbox to add this tag, or switch back to All.",
                )
            }
        } else {
            items(
                items = filteredPhotos,
                key = { it.mediaStoreId },
                contentType = { "photo_tile" },
            ) { photo ->
                val applied = selectedFilters[photo.id] ?: FilterPreset.ORIGINAL
                PhotoThumbnailTile(
                    photo = photo,
                    gridColumns = gridColumns,
                    appliedPreset = applied,
                    onPhotoClick = handleTileClick,
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }, key = "footer_note") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "VAULT SYNCED · ${uiState.allPhotos.size} DEVICE FRAMES",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.1.em,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
    }
}

@Composable
private fun QuickDensityPanel(
    gridColumns: Int,
    onSetGridColumns: (Int) -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLowest)
            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "GRID COLUMNS (3–10)",
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.08.em,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = densityLabel(gridColumns),
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = colors.secondary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StepperCircleButton(
                icon = Icons.Outlined.Remove,
                enabled = gridColumns > 3,
                onClick = { onSetGridColumns(gridColumns - 1) },
            )
            Slider(
                value = gridColumns.toFloat(),
                onValueChange = { onSetGridColumns(it.roundToInt()) },
                valueRange = 3f..10f,
                steps = 6,
                colors = SliderDefaults.colors(
                    thumbColor = colors.primary,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.surfaceHighest,
                ),
                modifier = Modifier.weight(1f),
            )
            StepperCircleButton(
                icon = Icons.Outlined.Add,
                enabled = gridColumns < 10,
                onClick = { onSetGridColumns(gridColumns + 1) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(3, 4, 6, 8, 10).forEach { cols ->
                val active = gridColumns == cols
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.primary else colors.surfaceContainer)
                        .clickable { onSetGridColumns(cols) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$cols col",
                        fontFamily = PlusJakartaSans,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 11.sp,
                        color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.hairline, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurface,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun TagFilterBar(
    uiState: KeepsakeUiState,
    onSelectTag: (String) -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    val tags = remember(uiState.photoMetaById) { uiState.availableGalleryTags }
    val tagCounts = remember(tags, uiState.allPhotos, uiState.photoMetaById) {
        tags.associateWith { tag -> uiState.countForFilter(tag) }
    }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(tags, key = { it }) { tag ->
            val selected = uiState.activeFilterTag.equals(tag, ignoreCase = true)
            val count = tagCounts[tag] ?: 0
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else colors.surfaceLow)
                    .then(
                        if (!selected) {
                            Modifier.border(1.dp, colors.hairline, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectTag(tag) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = tag,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                )
                Text(
                    text = count.toString(),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    color = if (selected) colors.onPrimary.copy(alpha = 0.72f) else colors.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun MemoryEchoCard(
    photo: PhotoItem,
    onRevisitClick: () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val request = remember(photo.id) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(Size(960, 576))
            .precision(Precision.INEXACT)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLowest)
            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(192.dp)
                .clickable(onClick = onRevisitClick),
        ) {
            Crossfade(
                targetState = request,
                animationSpec = tween(durationMillis = 420),
                label = "memoryEchoCrossfade",
            ) { currentRequest ->
                AsyncImage(
                    model = currentRequest,
                    contentDescription = "Memory Echo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.72f),
                            )
                        )
                    ),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9FAF9F6))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFC49A6C)),
                )
                Text(
                    text = "MEMORY ECHO",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = Color(0xFF1A1A1A),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = MediaStoreRepository.formatShortDate(photo.dateTakenMillis).uppercase(),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    letterSpacing = 0.06.em,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "“Quiet frames stay with you longer than loud moments.”",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceLow)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "${photo.bucketName} · ${photo.displayName}",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(onClick = onRevisitClick)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Revisit",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.onPrimary,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

fun densityLabel(cols: Int): String {
    return when (cols) {
        3 -> "Archival · 3 Columns"
        4 -> "Curated · 4 Columns"
        5 -> "Balanced · 5 Columns"
        6 -> "Compact · 6 Columns"
        7 -> "Dense · 7 Columns"
        8 -> "Contact Sheet · 8 Columns"
        9 -> "Archive Grid · 9 Columns"
        else -> "Micro Vault · 10 Columns"
    }
}
