package com.keepsake.gallery.ui.components

import android.content.Context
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

fun thumbSizeForColumns(gridColumns: Int): Int = when {
    gridColumns <= 3 -> 320
    gridColumns <= 5 -> 240
    gridColumns <= 7 -> 160
    else -> 112
}

fun thumbnailCacheKey(mediaStoreId: Long, gridColumns: Int): String =
    "${mediaStoreId}_${thumbSizeForColumns(gridColumns)}"

fun buildThumbnailRequest(
    context: Context,
    photo: PhotoItem,
    gridColumns: Int,
): ImageRequest {
    val thumbSizePx = thumbSizeForColumns(gridColumns)
    val cacheKey = "${photo.mediaStoreId}_$thumbSizePx"
    val modelData: Any = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStoreThumbRequest(photo.uri, thumbSizePx.coerceAtMost(256))
    } else {
        photo.uri
    }
    return ImageRequest.Builder(context)
        .data(modelData)
        .size(Size(thumbSizePx, thumbSizePx))
        .precision(Precision.INEXACT)
        .bitmapConfig(Bitmap.Config.RGB_565)
        .allowHardware(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .memoryCacheKey(cacheKey)
        .diskCacheKey(cacheKey)
        .crossfade(false)
        .build()
}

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
    val request = remember(photo.mediaStoreId, gridColumns) {
        buildThumbnailRequest(context, photo, gridColumns)
    }
    val colorFilter = remember(appliedPreset) {
        appliedPreset.toColorMatrix()?.let { ColorFilter.colorMatrix(it) }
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
