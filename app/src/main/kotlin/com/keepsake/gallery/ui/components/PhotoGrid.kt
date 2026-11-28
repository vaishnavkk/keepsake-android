package com.keepsake.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens

/**
 * High-performance square 1:1 archival tile with zero rounded corners (per DESIGN.md)
 * and resolution-aware Coil thumbnail caching.
 */
@Composable
fun PhotoThumbnailTile(
    photo: PhotoItem,
    gridColumns: Int,
    appliedPreset: FilterPreset = FilterPreset.ORIGINAL,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val thumbSizePx = remember(gridColumns) {
        when {
            gridColumns <= 3 -> 420
            gridColumns <= 5 -> 280
            gridColumns <= 7 -> 180
            else -> 128
        }
    }

    val colorFilter = remember(appliedPreset) {
        appliedPreset.toColorMatrix()?.let { ColorFilter.colorMatrix(it) }
    }

    val request = remember(photo.id, thumbSizePx) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(thumbSizePx)
            .memoryCacheKey("thumb_${photo.id}_$thumbSizePx")
            .diskCacheKey("thumb_${photo.id}")
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = request,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize(),
        )

        if (appliedPreset != FilterPreset.ORIGINAL && gridColumns <= 7) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.goldAccent),
            )
        }
    }
}
