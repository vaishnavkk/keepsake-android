package com.keepsake.gallery.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.ui.theme.KeepsakeThemeTokens

/**
 * High-performance square 1:1 archival tile with zero rounded corners,
 * flat drawing surface, strictly downsampled RGB_565 hardware thumbnails,
 * and zero per-tile shadow/blur/overlay allocations.
 */
@Composable
fun PhotoThumbnailTile(
    photo: PhotoItem,
    gridColumns: Int,
    appliedPreset: FilterPreset = FilterPreset.ORIGINAL,
    onPhotoClick: (PhotoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KeepsakeThemeTokens.colors
    val context = LocalContext.current
    val thumbSizePx = remember(gridColumns) {
        when {
            gridColumns <= 3 -> 320
            gridColumns <= 5 -> 240
            gridColumns <= 7 -> 160
            else -> 112
        }
    }

    val colorFilter = remember(appliedPreset) {
        appliedPreset.toColorMatrix()?.let { ColorFilter.colorMatrix(it) }
    }

    val request = remember(photo.mediaStoreId, thumbSizePx) {
        val modelData: Any = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStoreThumbRequest(photo.uri, thumbSizePx.coerceAtMost(256))
        } else {
            photo.uri
        }
        ImageRequest.Builder(context)
            .data(modelData)
            .size(Size(thumbSizePx, thumbSizePx))
            .precision(Precision.INEXACT)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey("${photo.mediaStoreId}_$thumbSizePx")
            .diskCacheKey("${photo.mediaStoreId}_$thumbSizePx")
            .crossfade(false)
            .build()
    }

    val clickHandler = remember(photo.id, onPhotoClick) {
        { onPhotoClick(photo) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(colors.surfaceContainer)
            .clickable(onClick = clickHandler),
    ) {
        AsyncImage(
            model = request,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
