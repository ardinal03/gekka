package com.aex.noctis.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import com.aex.noctis.domain.model.NoctisConstants.Storage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scoped MediaStore writer for Android 12+ storing Noctis photos & videos into `DCIM/Noctis/`
 * with ZERO broad storage permissions, validated `IS_PENDING` commits, `DATE_TAKEN` metadata,
 * and bounded filename length (ext4/f2fs `NAME_MAX` safe).
 */
class MediaStoreSaver(private val contentResolver: ContentResolver) {

    fun saveJpeg(
        bitmap: Bitmap,
        presetSlug: String = Storage.DEFAULT_SLUG,
        quality: Int = Storage.DEFAULT_JPEG_QUALITY,
        timestampMs: Long = System.currentTimeMillis()
    ): Uri? {
        if (bitmap.isRecycled) return null
        val fileName = buildFileName(
            prefix = Storage.PHOTO_PREFIX,
            slug = presetSlug,
            ext = Storage.JPEG_EXT,
            timestampMs = timestampMs
        )
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, Storage.MIME_JPEG)
            put(MediaStore.MediaColumns.RELATIVE_PATH, NOCTIS_RELATIVE_PATH)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = runCatching {
            contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        var convertedSrgb: Bitmap? = null
        return try {
            val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
            val bitmapToSave = if (bitmap.colorSpace != srgb) {
                createBitmap(
                    width = bitmap.width.coerceAtLeast(1),
                    height = bitmap.height.coerceAtLeast(1),
                    config = Bitmap.Config.ARGB_8888,
                    hasAlpha = true,
                    colorSpace = srgb
                ).also { target ->
                    Canvas(target).drawBitmap(bitmap, 0f, 0f, null)
                    convertedSrgb = target
                }
            } else {
                bitmap
            }
            contentResolver.openOutputStream(uri)?.use { stream ->
                val ok = bitmapToSave.compress(
                    Bitmap.CompressFormat.JPEG,
                    quality.coerceIn(Storage.MIN_JPEG_QUALITY, Storage.MAX_JPEG_QUALITY),
                    stream
                )
                if (!ok) error("Failed to compress JPEG to MediaStore.")
            } ?: error("MediaStore OutputStream unavailable.")

            val committed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, committed, null, null)
            if (updatedRows <= 0) error("Failed to commit IS_PENDING=0 for MediaStore photo.")
            uri
        } catch (_: Throwable) {
            discardPendingUri(uri)
            null
        } finally {
            convertedSrgb?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    fun createPendingVideoUri(
        presetSlug: String = Storage.DEFAULT_SLUG,
        timestampMs: Long = System.currentTimeMillis()
    ): Uri? {
        val fileName = buildFileName(
            prefix = Storage.VIDEO_PREFIX,
            slug = presetSlug,
            ext = Storage.MP4_EXT,
            timestampMs = timestampMs
        )
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, Storage.MIME_MP4)
            put(MediaStore.MediaColumns.RELATIVE_PATH, NOCTIS_RELATIVE_PATH)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return runCatching {
            contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()
    }

    fun commitPendingVideo(uri: Uri) {
        try {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, values, null, null)
            if (updatedRows <= 0) {
                discardPendingUri(uri)
            }
        } catch (_: Exception) {
            discardPendingUri(uri)
        }
    }

    fun discardPendingUri(uri: Uri) {
        try {
            contentResolver.delete(uri, null, null)
        } catch (_: Exception) {
            // Best-effort cleanup
        }
    }

    companion object {
        val NOCTIS_RELATIVE_PATH: String = "${Environment.DIRECTORY_DCIM}/${Storage.ALBUM_SUBFOLDER}/"
        private val SAFE_SLUG_REGEX = Regex("[^a-z0-9]+")
        private const val MAX_SLUG_LENGTH = 48

        fun buildFileName(prefix: String, slug: String, ext: String, timestampMs: Long): String {
            val stamp = SimpleDateFormat(Storage.FILE_TIMESTAMP_PATTERN, Locale.US).format(Date(timestampMs))
            val ms = String.format(Locale.US, "%03d", (timestampMs % 1_000L).coerceAtLeast(0L))
            val safeSlug = slug.lowercase(Locale.US)
                .replace(SAFE_SLUG_REGEX, "_")
                .trim('_')
                .take(MAX_SLUG_LENGTH)
                .trim('_')
                .ifEmpty { Storage.DEFAULT_SLUG }
            return "${prefix}_${stamp}_${ms}_${safeSlug}.$ext"
        }
    }
}
