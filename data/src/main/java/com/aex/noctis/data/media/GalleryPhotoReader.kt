package com.aex.noctis.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.aex.noctis.domain.camera.AspectRatioCropMath
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.NoctisConstants.Storage
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Privacy-safe camera EXIF subset (explicitly excludes all GPS/location tags).
 */
data class SafeExifMetadata(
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
 * Play Store compliant media reader:
 * - Reads Noctis's own committed `DCIM/Noctis/` captures permission-free on Android 12+ using
 *   scoped `Bundle` query args (`IS_PENDING = 0`, `IS_TRASHED = 0`, `QUERY_ARG_LIMIT`).
 * - Decodes 50MP/200MP S25 Ultra photos safely without OOM spikes + full 8-way EXIF orientation.
 */
class GalleryPhotoReader(private val contentResolver: ContentResolver) {

    fun listAppOwnedPhotos(limit: Int = Storage.DEFAULT_GALLERY_LIMIT): List<GalleryPhotoItem> {
        val safeLimit = limit.coerceAtLeast(1)
        val images = queryAppOwnedImages(safeLimit)
        val videos = queryAppOwnedVideos(safeLimit)
        return (images + videos)
            .sortedWith(compareByDescending<GalleryPhotoItem> { it.dateTakenMs }.thenByDescending { it.id })
            .take(safeLimit)
    }

    private fun queryAppOwnedImages(limit: Int): List<GalleryPhotoItem> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val queryArgs = buildNoctisQueryArgs(
            sortColumn = MediaStore.Images.Media.DATE_TAKEN,
            limit = limit
        )
        val items = mutableListOf<GalleryPhotoItem>()

        try {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                queryArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateTakenIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val dateAddedIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val rawTaken = cursor.getLong(dateTakenIdx)
                    val resolvedDateMs = if (rawTaken > 0L) rawTaken else cursor.getLong(dateAddedIdx) * 1_000L
                    items += GalleryPhotoItem(
                        id = id,
                        uri = MediaUri(uri.toString()),
                        displayName = cursor.getString(nameIdx) ?: "IMG_$id",
                        dateTakenMs = resolvedDateMs,
                        width = cursor.getInt(widthIdx),
                        height = cursor.getInt(heightIdx),
                        isVideo = false,
                        durationMs = 0L
                    )
                }
            }
        } catch (_: Exception) {
            // Gracefully return any items read so far if MediaStore is temporarily unavailable
        }
        return items
    }

    private fun queryAppOwnedVideos(limit: Int): List<GalleryPhotoItem> {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        val queryArgs = buildNoctisQueryArgs(
            sortColumn = MediaStore.Video.Media.DATE_TAKEN,
            limit = limit
        )
        val items = mutableListOf<GalleryPhotoItem>()

        try {
            contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                queryArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateTakenIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
                val dateAddedIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val rawTaken = cursor.getLong(dateTakenIdx)
                    val resolvedDateMs = if (rawTaken > 0L) rawTaken else cursor.getLong(dateAddedIdx) * 1_000L
                    items += GalleryPhotoItem(
                        id = id,
                        uri = MediaUri(uri.toString()),
                        displayName = cursor.getString(nameIdx) ?: "VID_$id",
                        dateTakenMs = resolvedDateMs,
                        width = cursor.getInt(widthIdx),
                        height = cursor.getInt(heightIdx),
                        isVideo = true,
                        durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L)
                    )
                }
            }
        } catch (_: Exception) {
            // Gracefully return any items read so far if MediaStore is temporarily unavailable
        }
        return items
    }

    private fun buildNoctisQueryArgs(sortColumn: String, limit: Int): Bundle = Bundle().apply {
        putString(
            ContentResolver.QUERY_ARG_SQL_SELECTION,
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
                "${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
                "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        )
        putStringArray(
            ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
            arrayOf(MediaStoreSaver.NOCTIS_RELATIVE_PATH)
        )
        putStringArray(
            ContentResolver.QUERY_ARG_SORT_COLUMNS,
            arrayOf(sortColumn)
        )
        putInt(
            ContentResolver.QUERY_ARG_SORT_DIRECTION,
            ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
        )
        putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
    }

    fun deleteAppOwnedPhoto(uri: Uri): Boolean = runCatching {
        contentResolver.delete(uri, null, null) > 0
    }.getOrDefault(false)

    fun readPhotoDateTakenMs(uri: Uri): Long? = runCatching {
        val exifDate = contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            raw?.let { text ->
                SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(text)?.time
            }
        }
        if (exifDate != null && exifDate > 0L) return@runCatching exifDate

        contentResolver.query(
            uri,
            arrayOf(MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val takenIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val addedIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val taken = if (takenIdx >= 0) cursor.getLong(takenIdx) else 0L
                if (taken > 0L) return@use taken
                val added = if (addedIdx >= 0) cursor.getLong(addedIdx) * 1_000L else 0L
                if (added > 0L) return@use added
            }
            null
        }
    }.getOrNull()

    fun decodeOrientedBitmap(uri: Uri, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            if (isVideoUri(uri)) {
                return@runCatching decodeVideoPosterBitmap(uri, safeMaxEdge)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, safeMaxEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
            val raw = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val orientation = runCatching {
                contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            applyOrientationAndScale(raw, orientation, safeMaxEdge)
        }.getOrNull()

    private fun isVideoUri(uri: Uri): Boolean {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
        return mime?.startsWith("video/") == true || uri.toString().contains("/video/")
    }

    private fun decodeVideoPosterBitmap(uri: Uri, maxEdgePx: Int): Bitmap? {
        val retrieved = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxEdgePx,
                        maxEdgePx
                    )
                }
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                    // Best-effort MediaMetadataRetriever release
                }
            }
        }.getOrNull()
        if (retrieved != null) return retrieved
        return runCatching {
            contentResolver.loadThumbnail(uri, Size(maxEdgePx, maxEdgePx), null)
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

    fun decodeOrientedBytes(
        jpegBytes: ByteArray,
        maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX,
        portraitTargetAspect: Float? = null
    ): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, safeMaxEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
            val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOpts) ?: return null
            val orientation = runCatching {
                ExifInterface(ByteArrayInputStream(jpegBytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            applyOrientationCropAndScale(raw, orientation, safeMaxEdge, portraitTargetAspect)
        }.getOrNull()

    private fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
        // Halve aggressively so 50MP (8160x6120) uses sampleSize=2 and 200MP (16320x12240) uses sampleSize=4
        // keeping decoded ARGB_8888 memory around ~50MB instead of ~190-250MB peak spikes.
        var sampleSize = 1
        val longest = maxOf(width, height)
        while ((longest / (sampleSize * 2)) >= maxEdgePx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun applyOrientationCropAndScale(
        raw: Bitmap,
        orientation: Int,
        maxEdgePx: Int,
        portraitTargetAspect: Float?
    ): Bitmap {
        if (portraitTargetAspect == null || !portraitTargetAspect.isFinite() || portraitTargetAspect <= 0f) {
            return applyOrientationAndScale(raw, orientation, maxEdgePx)
        }
        val swapsAxes = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        val uprightW = if (swapsAxes) raw.height else raw.width
        val uprightH = if (swapsAxes) raw.width else raw.height
        val cropRect = AspectRatioCropMath.computeStillCropRect(
            srcWidth = uprightW,
            srcHeight = uprightH,
            portraitTargetAspect = portraitTargetAspect
        )
        val isFullRect = cropRect.left == 0 &&
            cropRect.top == 0 &&
            cropRect.width == uprightW &&
            cropRect.height == uprightH
        val scale = if (maxOf(cropRect.width, cropRect.height) > maxEdgePx) {
            maxEdgePx.toFloat() / maxOf(cropRect.width, cropRect.height).toFloat()
        } else {
            1f
        }
        if (orientation == ExifInterface.ORIENTATION_NORMAL && isFullRect && scale >= 1f) {
            return raw
        }

        val outW = (cropRect.width * scale).roundToInt().coerceAtLeast(1)
        val outH = (cropRect.height * scale).roundToInt().coerceAtLeast(1)
        val target = createBitmap(
            width = outW,
            height = outH,
            config = Bitmap.Config.ARGB_8888,
            hasAlpha = true,
            colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        )
        return try {
            val matrix = Matrix().apply {
                postTranslate(-raw.width / 2f, -raw.height / 2f)
                postConcat(buildExifMatrix(orientation = orientation, scale = 1f))
                postTranslate(uprightW / 2f - cropRect.left, uprightH / 2f - cropRect.top)
                if (scale < 1f) postScale(scale, scale)
            }
            Canvas(target).drawBitmap(raw, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            raw.recycle()
            target
        } catch (t: Throwable) {
            if (!target.isRecycled) target.recycle()
            if (!raw.isRecycled) raw.recycle()
            throw t
        }
    }

    private fun applyOrientationAndScale(raw: Bitmap, orientation: Int, maxEdgePx: Int): Bitmap {
        val scale = if (maxOf(raw.width, raw.height) > maxEdgePx) {
            maxEdgePx.toFloat() / maxOf(raw.width, raw.height).toFloat()
        } else {
            1f
        }
        val matrix = buildExifMatrix(orientation = orientation, scale = scale)
        if (matrix.isIdentity) return raw

        return try {
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed != raw) raw.recycle()
            transformed
        } catch (t: Throwable) {
            raw.recycle()
            throw t
        }
    }

    private fun buildExifMatrix(orientation: Int, scale: Float): Matrix = Matrix().apply {
        if (scale < 1f) postScale(scale, scale)
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }
}
