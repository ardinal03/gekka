package com.aex.gekka.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.GekkaConstants.Storage
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scoped MediaStore writer for Android 12+ storing Gekka photos & videos into `DCIM/Gekka/`
 * with ZERO broad storage permissions, validated `IS_PENDING` commits, `DATE_TAKEN` metadata,
 * and bounded filename length (ext4/f2fs `NAME_MAX` safe).
 */
internal class MediaStoreSaver(private val contentResolver: ContentResolver) {

    fun hasEnoughStorageBytes(minBytes: Long): Boolean = runCatching {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        stat.availableBytes >= minBytes.coerceAtLeast(0L)
    }.getOrDefault(true)

    fun cleanupStalePendingMedia(olderThanMs: Long = DEFAULT_STALE_PENDING_AGE_MS) {
        val cutoffSeconds = ((System.currentTimeMillis() - olderThanMs) / 1_000L).coerceAtLeast(0L)
        for (relativePath in listOf(GEKKA_RELATIVE_PATH, GEKKA_ORIGINALS_RELATIVE_PATH, GEKKA_RAW_RELATIVE_PATH)) {
            val deleteArgs = Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
                        "${MediaStore.MediaColumns.IS_PENDING} = 1 AND " +
                        "${MediaStore.MediaColumns.DATE_ADDED} < ?"
                )
                putStringArray(
                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                    arrayOf(relativePath, cutoffSeconds.toString())
                )
                // Required on Android 11+ (minSdk 31): collection URIs hide IS_PENDING=1 rows by default.
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            }
            try {
                contentResolver.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, deleteArgs)
            } catch (e: Exception) {
                Timber.d(e, "Best-effort stale image cleanup for %s", relativePath)
            }
            if (relativePath == GEKKA_RELATIVE_PATH) {
                try {
                    contentResolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, deleteArgs)
                } catch (e: Exception) {
                    Timber.d(e, "Best-effort stale video cleanup")
                }
            }
        }
    }

    fun saveDngBytes(
        dngBytes: ByteArray,
        presetSlug: String = Storage.DEFAULT_SLUG,
        timestampMs: Long = System.currentTimeMillis()
    ): Uri? {
        if (dngBytes.isEmpty()) return null
        val fileName = buildFileName(
            prefix = Storage.PHOTO_PREFIX,
            slug = presetSlug,
            ext = "dng",
            timestampMs = timestampMs
        )
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
            put(MediaStore.MediaColumns.RELATIVE_PATH, GEKKA_RAW_RELATIVE_PATH)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching {
            contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        return try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(dngBytes)
            } ?: error("MediaStore DNG OutputStream unavailable.")

            val commit = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updated = contentResolver.update(uri, commit, null, null)
            if (updated <= 0) error("Failed to commit pending DNG.")
            uri
        } catch (e: Throwable) {
            Timber.w(e, "Failed to save DNG bytes to MediaStore")
            try {
                contentResolver.delete(uri, null, null)
            } catch (cleanupErr: Throwable) {
                Timber.d(cleanupErr, "Best-effort pending DNG cleanup")
            }
            null
        }
    }

    fun saveJpeg(
        bitmap: Bitmap,
        presetSlug: String = Storage.DEFAULT_SLUG,
        quality: Int = Storage.DEFAULT_JPEG_QUALITY,
        timestampMs: Long = System.currentTimeMillis(),
        exifMetadata: SafeExifMetadata? = null,
        relativePath: String = GEKKA_RELATIVE_PATH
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
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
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
                    convertedSrgb = target
                    Canvas(target).drawBitmap(bitmap, 0f, 0f, null)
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

            writeSafeNonGpsExif(uri = uri, exifMetadata = exifMetadata, timestampMs = timestampMs)

            val committed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, committed, null, null)
            if (updatedRows <= 0) error("Failed to commit IS_PENDING=0 for MediaStore photo.")
            uri
        } catch (e: Throwable) {
            Timber.w(e, "Failed to save JPEG bitmap to MediaStore")
            discardPendingUri(uri)
            null
        } finally {
            convertedSrgb?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    /**
     * Writes pre-encoded sRGB JPEG bytes directly into `DCIM/Gekka/` without a redundant
     * decode/re-encode cycle (used by live-LUT video snapshots).
     */
    fun saveRawJpegBytes(
        jpegBytes: ByteArray,
        presetSlug: String = Storage.DEFAULT_SLUG,
        timestampMs: Long = System.currentTimeMillis(),
        exifMetadata: SafeExifMetadata? = null,
        relativePath: String = GEKKA_RELATIVE_PATH
    ): Uri? {
        if (jpegBytes.isEmpty()) return null
        val fileName = buildFileName(
            prefix = Storage.PHOTO_PREFIX,
            slug = presetSlug,
            ext = Storage.JPEG_EXT,
            timestampMs = timestampMs
        )
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, Storage.MIME_JPEG)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = runCatching {
            contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        return try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(jpegBytes)
                stream.flush()
            } ?: error("MediaStore OutputStream unavailable.")

            writeSafeNonGpsExif(uri = uri, exifMetadata = exifMetadata, timestampMs = timestampMs)

            val committed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, committed, null, null)
            if (updatedRows <= 0) error("Failed to commit IS_PENDING=0 for MediaStore photo.")
            uri
        } catch (e: Throwable) {
            Timber.w(e, "Failed to save raw JPEG bytes to MediaStore")
            discardPendingUri(uri)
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
            put(MediaStore.MediaColumns.RELATIVE_PATH, GEKKA_RELATIVE_PATH)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return runCatching {
            contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()
    }

    fun commitPendingVideo(uri: Uri): Boolean {
        return try {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, values, null, null)
            if (updatedRows > 0) {
                true
            } else {
                discardPendingUri(uri)
                false
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to commit pending video %s", uri)
            discardPendingUri(uri)
            false
        }
    }

    fun discardPendingUri(uri: Uri) {
        try {
            contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
            Timber.d(e, "Best-effort pending URI delete for %s", uri)
        }
    }

    private fun writeSafeNonGpsExif(
        uri: Uri,
        exifMetadata: SafeExifMetadata?,
        timestampMs: Long
    ) {
        try {
            contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                val fallbackDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(timestampMs))
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, GekkaConstants.Brand.APP_NAME)
                exif.setAttribute(ExifInterface.TAG_MAKE, exifMetadata?.make ?: Build.MANUFACTURER)
                exif.setAttribute(ExifInterface.TAG_MODEL, exifMetadata?.model ?: Build.MODEL)
                exif.setAttribute(ExifInterface.TAG_DATETIME, exifMetadata?.dateTimeOriginal ?: fallbackDate)
                exif.setAttribute(
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    exifMetadata?.dateTimeOriginal ?: fallbackDate
                )
                exif.setAttribute(
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    exifMetadata?.dateTimeOriginal ?: fallbackDate
                )
                exifMetadata?.exposureTime?.let { exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, it) }
                exifMetadata?.fNumber?.let { exif.setAttribute(ExifInterface.TAG_F_NUMBER, it) }
                exifMetadata?.isoSpeed?.let { exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it) }
                exifMetadata?.focalLength?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, it) }
                exifMetadata?.focalLength35mm?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, it) }
                exifMetadata?.whiteBalance?.let { exif.setAttribute(ExifInterface.TAG_WHITE_BALANCE, it) }
                exifMetadata?.flash?.let { exif.setAttribute(ExifInterface.TAG_FLASH, it) }
                // Guarantee zero GPS location metadata on every saved file (privacy invariant).
                GPS_EXIF_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
                exif.saveAttributes()
            }
        } catch (e: Exception) {
            Timber.d(e, "Best-effort EXIF preservation skipped for %s", uri)
        }
    }

    companion object {
        val GEKKA_RELATIVE_PATH: String = "${Environment.DIRECTORY_DCIM}/${Storage.ALBUM_SUBFOLDER}/"
        val GEKKA_ORIGINALS_RELATIVE_PATH: String =
            "${Environment.DIRECTORY_DCIM}/${Storage.ALBUM_SUBFOLDER}/${Storage.ORIGINALS_SUBFOLDER}/"
        val GEKKA_RAW_RELATIVE_PATH: String =
            "${Environment.DIRECTORY_DCIM}/${Storage.ALBUM_SUBFOLDER}/RAW/"
        private val SAFE_SLUG_REGEX = Regex("[^a-z0-9]+")
        private const val MAX_SLUG_LENGTH = 48
        private const val DEFAULT_STALE_PENDING_AGE_MS = 10L * 60L * 1_000L
        private val GPS_EXIF_TAGS = arrayOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_AREA_INFORMATION
        )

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
