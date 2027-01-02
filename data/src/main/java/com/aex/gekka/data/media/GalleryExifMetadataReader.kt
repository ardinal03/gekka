package com.aex.gekka.data.media

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Privacy-safe camera EXIF subset (explicitly excludes all GPS/location tags).
 */
internal data class SafeExifMetadata(
    val make: String? = null,
    val model: String? = null,
    val dateTimeOriginal: String? = null,
    val exposureTime: String? = null,
    val fNumber: String? = null,
    val isoSpeed: String? = null,
    val focalLength: String? = null,
    val focalLength35mm: String? = null,
    val whiteBalance: String? = null,
    val flash: String? = null
)

/**
 * Reads privacy-safe EXIF metadata, upright media dimensions, video durations, and picker-safe
 * timestamps without allocating full bitmaps.
 */
internal class GalleryExifMetadataReader(private val contentResolver: ContentResolver) {

    fun readExternalMediaInfo(uri: Uri): GalleryPhotoReader.ExternalMediaInfo {
        if (isVideoUri(uri)) {
            val probed = probeVideoMetadata(uri)
            return GalleryPhotoReader.ExternalMediaInfo(
                isVideo = true,
                width = probed?.first ?: 0,
                height = probed?.second ?: 0,
                durationMs = probed?.third ?: 0L
            )
        }
        val dims = readUprightDimensions(uri)
        return GalleryPhotoReader.ExternalMediaInfo(
            isVideo = false,
            width = dims?.first ?: 0,
            height = dims?.second ?: 0,
            durationMs = 0L
        )
    }

    fun readUprightDimensions(uri: Uri): Pair<Int, Int>? {
        if (isVideoUri(uri)) {
            val probed = probeVideoMetadata(uri) ?: return null
            return if (probed.first > 0 && probed.second > 0) probed.first to probed.second else null
        }
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val rawW = opts.outWidth
            val rawH = opts.outHeight
            if (rawW <= 0 || rawH <= 0) return@runCatching null
            val orient = contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val swapsAxes = orient == ExifInterface.ORIENTATION_ROTATE_90 ||
                orient == ExifInterface.ORIENTATION_ROTATE_270 ||
                orient == ExifInterface.ORIENTATION_TRANSPOSE ||
                orient == ExifInterface.ORIENTATION_TRANSVERSE
            if (swapsAxes) rawH to rawW else rawW to rawH
        }.getOrNull()
    }

    fun readPhotoDateTakenMs(uri: Uri): Long? {
        val exifDate = runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::parseExifTimestampMs)
            }
        }.getOrNull()
        if (exifDate != null && exifDate > 0L) return exifDate

        // Query DATE_TAKEN alone first so Android Photo Picker URIs (`content://media/picker/...`,
        // which only expose PickerMediaColumns and reject DATE_ADDED) succeed cleanly.
        val dateTaken = runCatching {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATE_TAKEN),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                    val taken = if (takenIdx >= 0) cursor.getLong(takenIdx) else 0L
                    taken.takeIf { it > 0L }
                } else {
                    null
                }
            }
        }.getOrNull()
        if (dateTaken != null) return dateTaken

        return runCatching {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATE_ADDED),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val addedMs = if (addedIdx >= 0) cursor.getLong(addedIdx) * 1_000L else 0L
                    addedMs.takeIf { it > 0L }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun readSafeExifFromBytes(jpegBytes: ByteArray): SafeExifMetadata? = runCatching {
        extractSafeExif(ExifInterface(ByteArrayInputStream(jpegBytes)))
    }.getOrNull()

    fun readSafeExifFromUri(uri: Uri): SafeExifMetadata? = runCatching {
        contentResolver.openInputStream(uri)?.use { stream ->
            extractSafeExif(ExifInterface(stream))
        }
    }.getOrNull()

    fun isVideoUri(uri: Uri): Boolean {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.startsWith("video/", ignoreCase = true) ||
            uri.toString().contains("/video/", ignoreCase = true)
    }

    private fun probeVideoMetadata(uri: Uri): Triple<Int, Int, Long>? {
        val retriever = MediaMetadataRetriever()
        return try {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                val rawW = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0
                val rawH = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                )?.toIntOrNull() ?: 0
                val dur = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val normRot = ((rot % 360) + 360) % 360
                val uprightW = if (normRot == 90 || normRot == 270) rawH else rawW
                val uprightH = if (normRot == 90 || normRot == 270) rawW else rawH
                Triple(uprightW, uprightH, dur)
            }
        } catch (e: IOException) {
            Timber.w(e, "IO failure probing video metadata for %s", uri)
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure probing video metadata for %s", uri)
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument probing video metadata for %s", uri)
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state probing video metadata for %s", uri)
            null
        } finally {
            try {
                retriever.release()
            } catch (e: IOException) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
        }
    }

    private fun parseExifTimestampMs(text: String): Long? {
        val patterns = arrayOf("yyyy:MM:dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(text)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return null
    }

    private fun extractSafeExif(exif: ExifInterface): SafeExifMetadata = SafeExifMetadata(
        make = exif.getAttribute(ExifInterface.TAG_MAKE),
        model = exif.getAttribute(ExifInterface.TAG_MODEL),
        dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
        exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME),
        fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER),
        isoSpeed = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY),
        focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH),
        focalLength35mm = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM),
        whiteBalance = exif.getAttribute(ExifInterface.TAG_WHITE_BALANCE),
        flash = exif.getAttribute(ExifInterface.TAG_FLASH)
    )
}
