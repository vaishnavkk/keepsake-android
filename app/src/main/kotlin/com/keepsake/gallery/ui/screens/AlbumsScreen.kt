package com.keepsake.gallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterHdr
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import com.keepsake.gallery.ui.components.EmptyGalleryState
import com.keepsake.gallery.ui.components.GalleryPermissionCard
import com.keepsake.gallery.ui.components.PhotoThumbnailTile
import com.keepsake.gallery.ui.state.AlbumDetailTarget
import com.keepsake.gallery.ui.state.KeepsakeUiState
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens
import com.keepsake.gallery.ui.theme.PlusJakartaSans
import java.util.Locale

@Composable
fun AlbumsScreen(
    uiState: KeepsakeUiState,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onSearchChange: (String) -> Unit,
    onNewAlbumClick: () -> Unit,
    onVibeClick: (VibeCategory) -> Unit,
    onAlbumClick: (AlbumCollection) -> Unit,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val query = uiState.albumSearchQuery.trim().lowercase(Locale.US)

    val vibeCards = remember(query) {
        VibeCategory.entries.filter {
            query.isBlank() || it.displayName.lowercase(Locale.US).contains(query)
        }
    }

    val combinedFolders = remember(uiState.placeholderAlbums, uiState.deviceFolders, query) {
        (uiState.placeholderAlbums + uiState.deviceFolders).filter {
            query.isBlank() ||
                it.name.lowercase(Locale.US).contains(query) ||
                it.tag.lowercase(Locale.US).contains(query)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding,
            bottom = bottomContentPadding,
        ),
    ) {
        item(key = "albums_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Albums",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                        letterSpacing = (-0.02).em,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "Archived moments & collections",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .clickable(onClick = onNewAlbumClick)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "New Album",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.onPrimary,
                    )
                }
            }
        }

        item(key = "albums_search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.albumSearchQuery.isEmpty()) {
                        Text(
                            text = "Search albums or vibe...",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.Normal,
                            fontSize = 14.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = uiState.albumSearchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = PlusJakartaSans,
                            fontSize = 14.sp,
                            color = colors.onSurface,
                        ),
                        cursorBrush = SolidColor(colors.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (!uiState.hasMediaPermission) {
            item(key = "albums_permission") {
                GalleryPermissionCard(
                    onGrantPermission = onGrantPermission,
                    onOpenSettings = onOpenAppSettings,
                )
            }
        }

        if (vibeCards.isNotEmpty()) {
            item(key = "vibe_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "VIBE COLLECTIONS",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.08.em,
                        color = colors.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .height(18.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = vibeCards.size.toString(),
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            val rows = vibeCards.chunked(2)
            items(rows.size, key = { idx -> "vibe_row_$idx" }) { rowIndex ->
                val pair = rows[rowIndex]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { vibe ->
                        VibeCollectionCard(
                            vibe = vibe,
                            count = uiState.photosForVibe(vibe).size,
                            coverUri = uiState.coverUriForVibe(vibe),
                            onClick = { onVibeClick(vibe) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "device_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "DEVICE & CUSTOM",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "${combinedFolders.size} ${if (combinedFolders.size == 1) "album" else "albums"}",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (combinedFolders.isEmpty()) {
            item(key = "device_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceLow)
                        .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No albums match \"${uiState.albumSearchQuery}\"",
                        fontFamily = PlusJakartaSans,
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(combinedFolders, key = { it.id }) { album ->
                DeviceAlbumRow(
                    album = album,
                    onClick = { onAlbumClick(album) },
                )
            }
        }

        item(key = "vault_footer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.goldAccent),
                    )
                    Text(
                        text = "Device Archive Ready",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.onSurface,
                    )
                }
                Text(
                    text = "${uiState.allPhotos.size} ITEMS INDEXED",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VibeCollectionCard(
    vibe: VibeCategory,
    count: Int,
    coverUri: android.net.Uri?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val countLabel = "$count ${if (count == 1) "photo" else "photos"}"

    val icon: ImageVector = when (vibe) {
        VibeCategory.FRIENDS -> Icons.Outlined.Group
        VibeCategory.LANDSCAPE -> Icons.Outlined.FilterHdr
        VibeCategory.SOLO -> Icons.Outlined.Person
        VibeCategory.ABSTRACT -> Icons.Outlined.Grain
    }

    Column(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.hairline, RoundedCornerShape(12.dp)),
        ) {
            if (coverUri != null) {
                val req = remember(coverUri) {
                    ImageRequest.Builder(context)
                        .data(coverUri)
                        .size(480)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = "${vibe.displayName} Collection",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.28f),
                                )
                            )
                        ),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.Center),
                )
            }

            // Cleanly aligned top-right photo-count pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceGlass)
                    .border(1.dp, colors.hairline, CircleShape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = countLabel,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = colors.onSurface,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = vibe.displayName,
                fontFamily = PlusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = colors.onSurface,
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun DeviceAlbumRow(
    album: AlbumCollection,
    onClick: () -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val countLabel = "${album.photoCount} ${if (album.photoCount == 1) "photo" else "photos"}"

    val leadingIcon: ImageVector? = when {
        album.id == "device-downloads" -> Icons.Outlined.Download
        album.id == "device-screenshots" -> Icons.Outlined.Screenshot
        album.coverUri == null && !album.isDeviceFolder -> Icons.Outlined.PhotoAlbum
        album.coverUri == null -> Icons.Outlined.Folder
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (leadingIcon != null && (album.id == "device-downloads" || album.id == "device-screenshots" || album.coverUri == null)) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = colors.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                } else if (album.coverUri != null) {
                    val req = remember(album.coverUri) {
                        ImageRequest.Builder(context)
                            .data(album.coverUri)
                            .size(160)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.name,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = countLabel,
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                    if (album.tag.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (album.isAccentTag) colors.secondary else colors.outlineVariant),
                        )
                        Text(
                            text = album.tag.uppercase(Locale.US),
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.06.em,
                            color = if (album.isAccentTag) colors.secondary else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun AlbumDetailScreen(
    target: AlbumDetailTarget,
    gridColumns: Int,
    selectedFilterByPhotoId: Map<Long, FilterPreset>,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onPhotoClick: (PhotoItem, List<PhotoItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topContentPadding,
            bottom = bottomContentPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "detail_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = target.subtitle.uppercase(Locale.US),
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = colors.secondary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = target.title,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.02).em,
                    color = colors.onSurface,
                )
                Text(
                    text = "${target.photos.size} ${if (target.photos.size == 1) "frame" else "frames"} archived",
                    fontFamily = PlusJakartaSans,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (target.photos.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "detail_empty") {
                EmptyGalleryState(
                    title = "This collection is empty",
                    subtitle = "No matching device photos in this collection yet. Custom album curation arrives in Milestone 2.",
                )
            }
        } else {
            items(target.photos, key = { it.id }) { photo ->
                val applied = selectedFilterByPhotoId[photo.id] ?: FilterPreset.ORIGINAL
                PhotoThumbnailTile(
                    photo = photo,
                    gridColumns = gridColumns,
                    appliedPreset = applied,
                    onClick = { onPhotoClick(photo, target.photos) },
                )
            }
        }
    }
}

@Composable
fun CreateAlbumDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, tag: String) -> Unit,
) {
    val colors = KeepsakeThemeTokens.colors
    var name by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceLowest)
                .border(1.dp, colors.hairline, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "NEW COLLECTION",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.08.em,
                        color = colors.secondary,
                    )
                    Text(
                        text = "Create Album",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = colors.onSurface,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "ALBUM NAME",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.06.em,
                    color = colors.onSurfaceVariant,
                )
                DialogInputField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    placeholder = "e.g., Weekend Roadtrip",
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "OPTIONAL VIBE / TAG",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.06.em,
                    color = colors.onSurfaceVariant,
                )
                DialogInputField(
                    value = tag,
                    onValueChange = { tag = it.take(14) },
                    placeholder = "e.g., Curated, 35mm, Travel",
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = colors.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(if (name.isNotBlank()) colors.primary else colors.surfaceHighest)
                        .clickable(enabled = name.isNotBlank()) { onCreate(name, tag) }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Create",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = if (name.isNotBlank()) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    val colors = KeepsakeThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontFamily = PlusJakartaSans,
                fontSize = 14.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = PlusJakartaSans,
                fontSize = 14.sp,
                color = colors.onSurface,
            ),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
