package com.aex.gekka.data.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.GekkaConstants.Storage
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Decodes 50MP/200MP photos and video posters into bounded sRGB bitmaps with 8-way EXIF
 * orientation and optional aspect-ratio cropping.
 */
internal class GalleryBitmapDecoder(
    private val contentResolver: ContentResolver,
    private val metadataReader: GalleryExifMetadataReader
) {

    fun decodeOrientedBitmap(
        uri: Uri,
        maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX
    ): Bitmap? = runCatching {
        val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
        if (metadataReader.isVideoUri(uri)) {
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

    fun decodeOrientedBytes(
        jpegBytes: ByteArray,
        maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX,
        portraitTargetAspect: Float? = null
    ): Bitmap? = runCatching {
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
                } catch (e: IOException) {
                    Timber.d(e, "Best-effort MediaMetadataRetriever release")
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Best-effort MediaMetadataRetriever release")
                }
            }
        }.getOrNull()
        if (retrieved != null) return retrieved
        return runCatching {
            contentResolver.loadThumbnail(uri, Size(maxEdgePx, maxEdgePx), null)
        }.getOrNull()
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
        var succeeded = false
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
            succeeded = true
            allocated
        } finally {
            if (!succeeded) {
                target?.let { if (!it.isRecycled) it.recycle() }
                if (!raw.isRecycled) raw.recycle()
            }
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

        var succeeded = false
        return try {
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed !== raw && !raw.isRecycled) raw.recycle()
            succeeded = true
            transformed
        } finally {
            if (!succeeded && !raw.isRecycled) raw.recycle()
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

    companion object {
        fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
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
}
