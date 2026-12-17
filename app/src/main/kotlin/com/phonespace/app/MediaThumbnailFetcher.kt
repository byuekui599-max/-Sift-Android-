package com.phonespace.app

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ThumbnailUtils
import android.provider.MediaStore
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import com.phonespace.core.contract.MediaKind
import com.phonespace.core.contract.MediaThumbnailKey
import java.io.File
import kotlin.math.abs

/**
 * 纯本地 Coil 自定义 Fetcher：把纯 Kotlin 的 MediaThumbnailKey 安全解析为本地缩略图。
 *
 * 工程意义：
 * 1. :feature:* 界面层只需直接把 MediaThumbnailKey 传给 AsyncImage，不用碰 Android Uri/Cursor；
 * 2. 严格本地读取（loadThumbnail / ThumbnailUtils / BitmapFactory），绝不发任何网络请求；
 * 3. 在假数据模式下遇到 /fake/ 虚拟路径也能生成可预览的占位缩略图。
 */
class MediaThumbnailFetcher(
    private val context: Context,
    private val key: MediaThumbnailKey,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        if (key.filePath.startsWith("/fake/")) {
            val placeholder = createFakePlaceholderBitmap(key)
            return ImageFetchResult(
                image = placeholder.asImage(),
                isSampled = false,
                dataSource = DataSource.MEMORY,
            )
        }

        val bitmap = loadRealThumbnailBitmap() ?: return null
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private fun loadRealThumbnailBitmap(): Bitmap? {
        val targetSize = Size(480, 480)
        // 1. 优先通过 MediaStore ID 调用系统级缩略图缓存（包括回收站内的已授权条目）
        val mediaId = key.mediaId
        if (mediaId != null) {
            val baseUri = when (key.mediaKind) {
                MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = ContentUris.withAppendedId(baseUri, mediaId)
            val fromMediaStore = runCatching {
                context.contentResolver.loadThumbnail(uri, targetSize, null)
            }.getOrNull()
            if (fromMediaStore != null) return fromMediaStore
        }

        // 2. 回退到底层文件路径解码
        val file = File(key.filePath)
        if (!file.exists()) return null

        return when (key.mediaKind) {
            MediaKind.VIDEO -> runCatching {
                ThumbnailUtils.createVideoThumbnail(file, targetSize, null)
            }.getOrNull()

            MediaKind.IMAGE -> decodeDownsampledFile(file, maxSide = 480)
            else -> null
        }
    }

    private fun decodeDownsampledFile(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val origMax = maxOf(bounds.outWidth, bounds.outHeight)
        if (origMax <= 0) return null

        var sample = 1
        while (origMax / (sample * 2) >= maxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    private fun createFakePlaceholderBitmap(key: MediaThumbnailKey): Bitmap {
        val bmp = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val palette = intArrayOf(
            Color.rgb(91, 141, 239),
            Color.rgb(86, 179, 134),
            Color.rgb(219, 128, 84),
            Color.rgb(149, 117, 205),
        )
        val bg = palette[abs(key.filePath.hashCode()) % palette.size]
        canvas.drawColor(bg)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        val name = key.filePath.substringAfterLast('/').take(18)
        val tag = if (key.isTrashed) "回收站示例图" else if (key.mediaKind == MediaKind.VIDEO) "视频示例" else "照片示例"
        canvas.drawText(tag, 180f, 165f, paint)
        paint.textSize = 22f
        canvas.drawText(name, 180f, 210f, paint)
        return bmp
    }

    class Factory(
        private val appContext: Context,
    ) : Fetcher.Factory<MediaThumbnailKey> {
        override fun create(
            data: MediaThumbnailKey,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher {
            return MediaThumbnailFetcher(appContext, data)
        }
    }
}
