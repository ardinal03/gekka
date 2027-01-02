package com.aex.gekka.data.media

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
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.GekkaConstants.Storage
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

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
 * Play Store compliant media reader:
 * - Reads Gekka's own committed `DCIM/Gekka/` captures permission-free on Android 12+ using
 *   scoped `Bundle` query args (`IS_PENDING = 0`, `IS_TRASHED = 0`, `QUERY_ARG_LIMIT`).
 * - Decodes 50MP/200MP S25 Ultra photos safely without OOM spikes + full 8-way EXIF orientation.
 */
public class GalleryPhotoReader(private val contentResolver: ContentResolver) {

    private data class IndexedGalleryItem(
        val dateAddedSec: Long,
        val item: GalleryPhotoItem
    )

    public fun listAppOwnedPhotos(limit: Int = Storage.DEFAULT_GALLERY_LIMIT): List<GalleryPhotoItem> {
        val safeLimit = limit.coerceAtLeast(1)
        val images = queryAppOwnedImages(safeLimit)
        val videos = queryAppOwnedVideos(safeLimit)
        // Sort strictly by DATE_ADDED DESC (matching SQL query order) so freshly captured or
        // exported photos (including edits of older 2022 shots) always appear first at index 0,
        // while preserving original EXIF dateTakenMs for Info Sheet & Date Stamp.
        return (images + videos)
            .sortedWith(
                compareByDescending<IndexedGalleryItem> { it.dateAddedSec }
                    .thenByDescending { it.item.id }
            )
            .map { it.item }
            .take(safeLimit)
    }

    private fun queryAppOwnedImages(limit: Int): List<IndexedGalleryItem> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val queryArgs = buildGekkaQueryArgs(
            sortColumn = MediaStore.Images.Media.DATE_ADDED,
            limit = limit
        )
        val items = mutableListOf<IndexedGalleryItem>()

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
                    val rawAddedSec = cursor.getLong(dateAddedIdx)
                    val resolvedDateMs = if (rawTaken > 0L) rawTaken else rawAddedSec * 1_000L
                    val sortKeySec = if (rawAddedSec > 0L) rawAddedSec else resolvedDateMs / 1_000L
                    items += IndexedGalleryItem(
                        dateAddedSec = sortKeySec,
                        item = GalleryPhotoItem(
                            id = id,
                            uri = MediaUri(uri.toString()),
                            displayName = cursor.getString(nameIdx) ?: "IMG_$id",
                            dateTakenMs = resolvedDateMs,
                            width = cursor.getInt(widthIdx),
                            height = cursor.getInt(heightIdx),
                            isVideo = false,
                            durationMs = 0L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "MediaStore image query failed; returning %d items", items.size)
        }
        return items
    }

    private fun queryAppOwnedVideos(limit: Int): List<IndexedGalleryItem> {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.ORIENTATION,
            MediaStore.Video.Media.DURATION
        )
        val queryArgs = buildGekkaQueryArgs(
            sortColumn = MediaStore.Video.Media.DATE_ADDED,
            limit = limit
        )
        val items = mutableListOf<IndexedGalleryItem>()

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
                val orientationIdx = cursor.getColumnIndex(MediaStore.Video.Media.ORIENTATION)
                val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val rawTaken = cursor.getLong(dateTakenIdx)
                    val rawAddedSec = cursor.getLong(dateAddedIdx)
                    val resolvedDateMs = if (rawTaken > 0L) rawTaken else rawAddedSec * 1_000L
                    val sortKeySec = if (rawAddedSec > 0L) rawAddedSec else resolvedDateMs / 1_000L
                    val rawW = cursor.getInt(widthIdx)
                    val rawH = cursor.getInt(heightIdx)
                    val rot = if (orientationIdx >= 0) ((cursor.getInt(orientationIdx) % 360) + 360) % 360 else 0
                    val uprightW = if (rot == 90 || rot == 270) rawH else rawW
                    val uprightH = if (rot == 90 || rot == 270) rawW else rawH
                    items += IndexedGalleryItem(
                        dateAddedSec = sortKeySec,
                        item = GalleryPhotoItem(
                            id = id,
                            uri = MediaUri(uri.toString()),
                            displayName = cursor.getString(nameIdx) ?: "VID_$id",
                            dateTakenMs = resolvedDateMs,
                            width = uprightW,
                            height = uprightH,
                            isVideo = true,
                            durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "MediaStore video query failed; returning %d items", items.size)
        }
        return items
    }

    private fun buildGekkaQueryArgs(sortColumn: String, limit: Int): Bundle = Bundle().apply {
        putString(
            ContentResolver.QUERY_ARG_SQL_SELECTION,
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
                "${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
                "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        )
        putStringArray(
            ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
            arrayOf(MediaStoreSaver.GEKKA_RELATIVE_PATH)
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

    public fun deleteAppOwnedPhoto(uri: Uri): Boolean = runCatching {
        contentResolver.delete(uri, null, null) > 0
    }.getOrDefault(false)

    public data class ExternalMediaInfo(
        val isVideo: Boolean,
        val width: Int,
        val height: Int,
        val durationMs: Long
    )

    /**
     * Reads true MIME type (video vs image), upright pixel dimensions, and video duration for
     * external Photo Picker / Share URIs (including `content://media/picker/...` & WhatsApp URIs).
     */
    public fun readExternalMediaInfo(uri: Uri): ExternalMediaInfo {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        val isVideo = mime.startsWith("video/", ignoreCase = true) ||
            uri.toString().contains("/video/", ignoreCase = true)
        if (isVideo) {
            val retriever = android.media.MediaMetadataRetriever()
            return try {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                } ?: return ExternalMediaInfo(isVideo = true, width = 0, height = 0, durationMs = 0L)
                val rawW = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0
                val rawH = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                )?.toIntOrNull() ?: 0
                val dur = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val normRot = ((rot % 360) + 360) % 360
                val uprightW = if (normRot == 90 || normRot == 270) rawH else rawW
                val uprightH = if (normRot == 90 || normRot == 270) rawW else rawH
                ExternalMediaInfo(isVideo = true, width = uprightW, height = uprightH, durationMs = dur)
            } catch (e: Throwable) {
                Timber.w(e, "Failed to read external video metadata for %s", uri)
                ExternalMediaInfo(isVideo = true, width = 0, height = 0, durationMs = 0L)
            } finally {
                try {
                    retriever.release()
                } catch (e: Exception) {
                    Timber.d(e, "Best-effort MediaMetadataRetriever release")
                }
            }
        }
        val dims = readUprightDimensions(uri)
        return ExternalMediaInfo(
            isVideo = false,
            width = dims?.first ?: 0,
            height = dims?.second ?: 0,
            durationMs = 0L
        )
    }

    /**
     * Reads true upright pixel dimensions for external photos (EXIF-adjusted `inJustDecodeBounds`)
     * or videos (`MediaMetadataRetriever` rotation-adjusted) without allocating full bitmaps.
     */
    public fun readUprightDimensions(uri: Uri): Pair<Int, Int>? {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.startsWith("video/", ignoreCase = true) ||
            uri.toString().contains("/video/", ignoreCase = true)
        ) {
            val retriever = android.media.MediaMetadataRetriever()
            return try {
                contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                } ?: return null
                val rawW = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0
                val rawH = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                )?.toIntOrNull() ?: 0
                if (rawW <= 0 || rawH <= 0) return null
                val normRot = ((rot % 360) + 360) % 360
                if (normRot == 90 || normRot == 270) rawH to rawW else rawW to rawH
            } catch (e: Throwable) {
                Timber.d(e, "Failed to probe video dimensions for %s", uri)
                null
            } finally {
                try {
                    retriever.release()
                } catch (e: Exception) {
                    Timber.d(e, "Best-effort MediaMetadataRetriever release")
                }
            }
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

    public fun readPhotoDateTakenMs(uri: Uri): Long? {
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

    public fun decodeOrientedBitmap(uri: Uri, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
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
                } catch (e: Exception) {
                    Timber.d(e, "Best-effort MediaMetadataRetriever release")
                }
            }
        }.getOrNull()
        if (retrieved != null) return retrieved
        return runCatching {
            contentResolver.loadThumbnail(uri, Size(maxEdgePx, maxEdgePx), null)
        }.getOrNull()
    }

    internal fun readSafeExifFromBytes(jpegBytes: ByteArray): SafeExifMetadata? = runCatching {
        extractSafeExif(ExifInterface(ByteArrayInputStream(jpegBytes)))
    }.getOrNull()

    internal fun readSafeExifFromUri(uri: Uri): SafeExifMetadata? = runCatching {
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

    internal fun decodeOrientedBytes(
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

    public companion object {
        internal fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
            // Use a 15/16 (93.75%) floor so 50MP (8160x6120 -> 4080) uses sampleSize=2 and
            // 200MP (16320x12240 -> 4080) uses sampleSize=4 against maxEdgePx=4096, avoiding
            // ~190-240MB ARGB_8888 raw decode spikes while keeping 12MP (4080x3060) at sampleSize=1.
            var sampleSize = 1
            val longest = maxOf(width, height)
            val targetFloor = ((maxEdgePx.coerceAtLeast(1) * 15) / 16).coerceAtLeast(1)
            while ((longest / (sampleSize * 2)) >= targetFloor) {
                sampleSize *= 2
            }
            return sampleSize
        }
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
        var target: Bitmap? = null
        return try {
            val allocated = createBitmap(
                width = outW,
                height = outH,
                config = Bitmap.Config.ARGB_8888,
                hasAlpha = true,
                colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            )
            target = allocated
            val matrix = Matrix().apply {
                postTranslate(-raw.width / 2f, -raw.height / 2f)
                postConcat(buildExifMatrix(orientation = orientation, scale = 1f))
                postTranslate(uprightW / 2f - cropRect.left, uprightH / 2f - cropRect.top)
                if (scale < 1f) postScale(scale, scale)
            }
            Canvas(allocated).drawBitmap(raw, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            raw.recycle()
            allocated
        } catch (t: Throwable) {
            target?.let { if (!it.isRecycled) it.recycle() }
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
