package com.keepsake.gallery.ui.components

import android.content.ContentResolver
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.annotation.RequiresApi
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options

/**
 * Wrapper data model for grid tiles so Coil invokes [MediaStoreThumbnailFetcher]
 * on Android 10+ (API 29+) to serve OS-cached thumbnails via [ContentResolver.loadThumbnail].
 */
data class MediaStoreThumbRequest(
    val uri: Uri,
    val sizePx: Int,
)

class MediaStoreThumbnailFetcher(
    private val data: MediaStoreThumbRequest,
    private val options: Options,
) : Fetcher {

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun fetch(): FetchResult {
        val targetSize = data.sizePx.coerceIn(112, 512)
        val bitmap = options.context.contentResolver.loadThumbnail(
            data.uri,
            Size(targetSize, targetSize),
            null,
        )
        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<MediaStoreThumbRequest> {
        override fun create(
            data: MediaStoreThumbRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStoreThumbnailFetcher(data, options)
            } else {
                null
            }
        }
    }
}
