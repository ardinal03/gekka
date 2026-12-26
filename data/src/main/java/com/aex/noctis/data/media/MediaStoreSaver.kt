package com.aex.noctis.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.aex.noctis.domain.model.NoctisConstants.Storage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scoped MediaStore writer for Android 12+ storing Noctis photos & videos into DCIM/Noctis
 * with ZERO broad storage permissions (Play Store compliant).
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
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                val ok = bitmap.compress(
                    Bitmap.CompressFormat.JPEG,
                    quality.coerceIn(Storage.MIN_JPEG_QUALITY, Storage.MAX_JPEG_QUALITY),
                    stream
                )
                if (!ok) error("Failed to compress JPEG to MediaStore.")
            } ?: error("MediaStore OutputStream unavailable.")

            val committed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, committed, null, null)
            uri
        } catch (_: Throwable) {
            try {
                contentResolver.delete(uri, null, null)
            } catch (_: Exception) {
                // Best-effort cleanup of failed pending row
            }
            null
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
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return runCatching {
            contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()
    }

    fun commitPendingVideo(uri: Uri) {
        try {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, values, null, null)
        } catch (_: Exception) {
            // Best-effort commit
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
        val NOCTIS_RELATIVE_PATH: String = "${Environment.DIRECTORY_DCIM}/${Storage.ALBUM_SUBFOLDER}"

        fun buildFileName(prefix: String, slug: String, ext: String, timestampMs: Long): String {
            val stamp = SimpleDateFormat(Storage.FILE_TIMESTAMP_PATTERN, Locale.US).format(Date(timestampMs))
            val safeSlug = slug.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { Storage.DEFAULT_SLUG }
            return "${prefix}_${stamp}_${safeSlug}.$ext"
        }
    }
}
