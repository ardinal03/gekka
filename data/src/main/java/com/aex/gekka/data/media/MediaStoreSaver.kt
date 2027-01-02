package com.aex.gekka.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.aex.gekka.domain.model.GekkaConstants.Storage
import timber.log.Timber
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scoped MediaStore writer for Android 12+ storing Gekka photos & videos into `DCIM/Gekka/`
 * with ZERO broad storage permissions, validated `IS_PENDING` commits, `DATE_TAKEN` metadata,
 * and bounded filename length (ext4/f2fs `NAME_MAX` safe).
 */
internal class MediaStoreSaver(private val contentResolver: ContentResolver) {

    private val exifWriter = MediaStoreExifWriter(contentResolver)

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
            } catch (e: SecurityException) {
                Timber.d(e, "Best-effort stale image cleanup for %s", relativePath)
            } catch (e: IllegalArgumentException) {
                Timber.d(e, "Best-effort stale image cleanup for %s", relativePath)
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort stale image cleanup for %s", relativePath)
            }
            if (relativePath == GEKKA_RELATIVE_PATH) {
                try {
                    contentResolver.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, deleteArgs)
                } catch (e: SecurityException) {
                    Timber.d(e, "Best-effort stale video cleanup")
                } catch (e: IllegalArgumentException) {
                    Timber.d(e, "Best-effort stale video cleanup")
                } catch (e: IllegalStateException) {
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
        return savePendingImage(
            fileName = buildFileName(Storage.PHOTO_PREFIX, presetSlug, "dng", timestampMs),
            mimeType = "image/x-adobe-dng",
            relativePath = GEKKA_RAW_RELATIVE_PATH,
            timestampMs = timestampMs,
            exifMetadata = null
        ) { stream ->
            stream.write(dngBytes)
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
            savePendingImage(
                fileName = buildFileName(Storage.PHOTO_PREFIX, presetSlug, Storage.JPEG_EXT, timestampMs),
                mimeType = Storage.MIME_JPEG,
                relativePath = relativePath,
                timestampMs = timestampMs,
                exifMetadata = exifMetadata
            ) { stream ->
                val ok = bitmapToSave.compress(
                    Bitmap.CompressFormat.JPEG,
                    quality.coerceIn(Storage.MIN_JPEG_QUALITY, Storage.MAX_JPEG_QUALITY),
                    stream
                )
                if (!ok) error("Failed to compress JPEG to MediaStore.")
            }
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
        return savePendingImage(
            fileName = buildFileName(Storage.PHOTO_PREFIX, presetSlug, Storage.JPEG_EXT, timestampMs),
            mimeType = Storage.MIME_JPEG,
            relativePath = relativePath,
            timestampMs = timestampMs,
            exifMetadata = exifMetadata,
            requireExifStrip = true
        ) { stream ->
            stream.write(jpegBytes)
            stream.flush()
        }
    }

    private inline fun savePendingImage(
        fileName: String,
        mimeType: String,
        relativePath: String,
        timestampMs: Long,
        exifMetadata: SafeExifMetadata?,
        requireExifStrip: Boolean = false,
        writeBlock: (OutputStream) -> Unit
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.DATE_TAKEN, timestampMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching {
            contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        var committed = false
        return try {
            contentResolver.openOutputStream(uri)?.use(writeBlock)
                ?: error("MediaStore OutputStream unavailable.")

            if (mimeType == Storage.MIME_JPEG) {
                val exifWritten = exifWriter.writeSafeNonGpsExif(
                    uri = uri,
                    exifMetadata = exifMetadata,
                    timestampMs = timestampMs,
                    stripGpsTags = { exif ->
                        GPS_EXIF_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
                    }
                )
                if (requireExifStrip && !exifWritten) {
                    throw IOException("Failed to strip GPS EXIF metadata before committing image.")
                }
            }

            val pendingClear = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, pendingClear, null, null)
            if (updatedRows <= 0) error("Failed to commit IS_PENDING=0 for MediaStore image.")
            committed = true
            uri
        } catch (e: IOException) {
            Timber.w(e, "IO failure saving pending image (%s) to MediaStore", fileName)
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure saving pending image (%s) to MediaStore", fileName)
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument saving pending image (%s) to MediaStore", fileName)
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state saving pending image (%s) to MediaStore", fileName)
            null
        } finally {
            if (!committed) {
                discardPendingUri(uri)
            }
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
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure committing pending video")
            discardPendingUri(uri)
            false
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument committing pending video")
            discardPendingUri(uri)
            false
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state committing pending video")
            discardPendingUri(uri)
            false
        }
    }

    fun discardPendingUri(uri: Uri) {
        try {
            contentResolver.delete(uri, null, null)
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort pending URI delete")
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Best-effort pending URI delete")
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort pending URI delete")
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
            ExifInterface.TAG_GPS_VERSION_ID,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_SATELLITES,
            ExifInterface.TAG_GPS_STATUS,
            ExifInterface.TAG_GPS_MEASURE_MODE,
            ExifInterface.TAG_GPS_DOP,
            ExifInterface.TAG_GPS_SPEED_REF,
            ExifInterface.TAG_GPS_SPEED,
            ExifInterface.TAG_GPS_TRACK_REF,
            ExifInterface.TAG_GPS_TRACK,
            ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
            ExifInterface.TAG_GPS_IMG_DIRECTION,
            ExifInterface.TAG_GPS_MAP_DATUM,
            ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
            ExifInterface.TAG_GPS_DEST_LATITUDE,
            ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
            ExifInterface.TAG_GPS_DEST_LONGITUDE,
            ExifInterface.TAG_GPS_DEST_BEARING_REF,
            ExifInterface.TAG_GPS_DEST_BEARING,
            ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
            ExifInterface.TAG_GPS_DEST_DISTANCE,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_AREA_INFORMATION,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_DIFFERENTIAL,
            ExifInterface.TAG_GPS_H_POSITIONING_ERROR
        )

        fun buildFileName(prefix: String, slug: String, ext: String, timestampMs: Long): String {
            val stamp = SimpleDateFormat(Storage.FILE_TIMESTAMP_PATTERN, Locale.US).format(Date(timestampMs))
            val ms = String.format(Locale.US, "%03d", Math.floorMod(timestampMs, 1_000L))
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
