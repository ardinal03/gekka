package com.aex.noctis.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.NoctisConstants.SignatureFrame
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.model.NoctisPalette
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.SignatureFrameLayout
import com.aex.noctis.domain.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Decoupled callback injected by the Composition Root (`:app/di`) so `:data` never depends on `:engine`.
 */
fun interface BitmapGrader {
    fun grade(source: Bitmap, grade: ResolvedShaderGrade, lutData: CubeLutData?): Bitmap
}

/**
 * Renders an optional Leica/Hasselblad-inspired minimalist editorial frame around a graded photo.
 * Auto-scales typography on narrow/tall aspect ratios so left & right metadata never collide.
 */
object SignatureFrameRenderer {

    fun applyIfEnabled(
        source: Bitmap,
        config: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String
    ): Bitmap {
        if (!config.enabled || source.isRecycled) return source

        val layout = SignatureFrameLayout.compute(
            photoWidth = source.width,
            photoHeight = source.height,
            config = config,
            deviceMarketingName = deviceMarketingName,
            presetName = presetName
        )

        val framed = createBitmap(layout.outputWidth, layout.outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(framed)

        val isWhite = config.style == SignatureFrameStyle.CLEAN_WHITE
        val bgColor = (if (isWhite) NoctisPalette.FRAME_BG_WHITE else NoctisPalette.FRAME_BG_MATTE_BLACK).toInt()
        val primaryTextColor = (
            if (isWhite) NoctisPalette.FRAME_PRIMARY_LIGHT_BG else NoctisPalette.FRAME_PRIMARY_DARK_BG
            ).toInt()
        val secondaryTextColor = (
            if (isWhite) NoctisPalette.FRAME_SECONDARY_LIGHT_BG else NoctisPalette.FRAME_SECONDARY_DARK_BG
            ).toInt()

        canvas.drawColor(bgColor)
        canvas.drawBitmap(source, layout.photoOffsetX.toFloat(), layout.photoOffsetY.toFloat(), null)

        val barTop = (layout.photoOffsetY + source.height).toFloat()
        val barCenterY = barTop + layout.bottomBarHeight * SignatureFrame.BAR_TEXT_BASELINE_RATIO
        var textSizePx = max(SignatureFrame.MIN_TEXT_SIZE_PX, layout.bottomBarHeight * SignatureFrame.TEXT_SIZE_RATIO)
        val marginX = layout.photoOffsetX.toFloat() +
            max(SignatureFrame.MIN_INNER_MARGIN_PX, layout.bottomBarHeight * SignatureFrame.INNER_MARGIN_RATIO)

        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTextColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = SignatureFrame.LEFT_LETTER_SPACING
            textAlign = Paint.Align.LEFT
        }

        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryTextColor
            textSize = textSizePx * SignatureFrame.RIGHT_TEXT_SCALE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = SignatureFrame.RIGHT_LETTER_SPACING
            textAlign = Paint.Align.RIGHT
        }

        // Prevent horizontal text collision on narrow/tall portrait crops
        val availableWidth = (layout.outputWidth.toFloat() - marginX * 2f).coerceAtLeast(1f)
        val dotFootprint = if (layout.leftText.isNotEmpty()) {
            textSizePx * SignatureFrame.DOT_RADIUS_RATIO * (1f + SignatureFrame.DOT_GAP_MULTIPLIER)
        } else {
            0f
        }
        val measuredTotal = dotFootprint +
            leftPaint.measureText(layout.leftText) +
            rightPaint.measureText(layout.rightText) +
            SignatureFrame.MIN_TEXT_GAP_PX
        if (measuredTotal > availableWidth) {
            val fitScale = (availableWidth / measuredTotal).coerceIn(0.35f, 1f)
            textSizePx = max(SignatureFrame.MIN_SCALED_TEXT_SIZE_PX, textSizePx * fitScale)
            leftPaint.textSize = textSizePx
            rightPaint.textSize = textSizePx * SignatureFrame.RIGHT_TEXT_SCALE
        }

        if (layout.leftText.isNotEmpty()) {
            val dotRadius = textSizePx * SignatureFrame.DOT_RADIUS_RATIO
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NoctisPalette.ACCENT_AMBER.toInt() }
            val dotCx = marginX + dotRadius
            val dotCy = barCenterY - textSizePx * SignatureFrame.DOT_OFFSET_Y_RATIO
            canvas.drawCircle(dotCx, dotCy, dotRadius, dotPaint)
            canvas.drawText(layout.leftText, dotCx + dotRadius * SignatureFrame.DOT_GAP_MULTIPLIER, barCenterY, leftPaint)
        }

        if (layout.rightText.isNotEmpty()) {
            canvas.drawText(
                layout.rightText,
                layout.outputWidth.toFloat() - marginX,
                barCenterY,
                rightPaint
            )
        }

        return framed
    }
}

/**
 * Scoped MediaStore saver for Android 12+ writing Noctis photos & videos into DCIM/Noctis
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
            runCatching { contentResolver.delete(uri, null, null) }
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
        runCatching {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, values, null, null)
        }
    }

    fun discardPendingUri(uri: Uri) {
        runCatching {
            contentResolver.delete(uri, null, null)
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

/**
 * Play Store compliant media reader:
 * - [listAppOwnedPhotos] reads Noctis's own DCIM/Noctis captures (requires ZERO storage permissions on Android 12+).
 * - [decodeOrientedBitmap] decodes ANY photo URI returned by Android System Photo Picker (`PickVisualMedia`),
 *   handling all 8 EXIF orientations (including selfie flips/transposes) via AndroidX [ExifInterface].
 */
class GalleryPhotoReader(private val contentResolver: ContentResolver) {

    fun listAppOwnedPhotos(limit: Int = Storage.DEFAULT_GALLERY_LIMIT): List<GalleryPhotoItem> {
        val safeLimit = limit.coerceAtLeast(1)
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("${MediaStoreSaver.NOCTIS_RELATIVE_PATH}%")
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val items = mutableListOf<GalleryPhotoItem>()

        runCatching {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext() && items.size < safeLimit) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    items += GalleryPhotoItem(
                        id = id,
                        uri = MediaUri(uri.toString()),
                        displayName = cursor.getString(nameIdx) ?: "IMG_$id",
                        dateTakenMs = cursor.getLong(dateIdx),
                        width = cursor.getInt(widthIdx),
                        height = cursor.getInt(heightIdx)
                    )
                }
            }
        }
        return items
    }

    fun decodeOrientedBitmap(uri: Uri, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > safeMaxEdge * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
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

            val scale = if (maxOf(raw.width, raw.height) > safeMaxEdge) {
                safeMaxEdge.toFloat() / maxOf(raw.width, raw.height).toFloat()
            } else {
                1f
            }

            val matrix = buildExifMatrix(orientation = orientation, scale = scale)
            if (matrix.isIdentity) return raw

            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed != raw) raw.recycle()
            transformed
        }.getOrNull()

    fun decodeOrientedBytes(jpegBytes: ByteArray, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > safeMaxEdge * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOpts) ?: return null
            val orientation = runCatching {
                ExifInterface(ByteArrayInputStream(jpegBytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            val scale = if (maxOf(raw.width, raw.height) > safeMaxEdge) {
                safeMaxEdge.toFloat() / maxOf(raw.width, raw.height).toFloat()
            } else {
                1f
            }
            val matrix = buildExifMatrix(orientation = orientation, scale = scale)
            if (matrix.isIdentity) return raw

            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed != raw) raw.recycle()
            transformed
        }.getOrNull()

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

/**
 * Concrete Android implementation of `:domain`'s [MediaRepository].
 */
class AndroidMediaRepository(
    private val saver: MediaStoreSaver,
    private val reader: GalleryPhotoReader,
    private val bitmapGrader: BitmapGrader
) : MediaRepository {

    override suspend fun listRecentPhotos(limit: Int): List<GalleryPhotoItem> =
        withContext(Dispatchers.IO) {
            reader.listAppOwnedPhotos(limit)
        }

    override suspend fun saveCapturedJpeg(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? = withContext(Dispatchers.IO) {
        val decoded = reader.decodeOrientedBytes(jpegBytes) ?: return@withContext null
        gradeFrameAndSave(
            decoded = decoded,
            grade = grade,
            lutData = lutData,
            presetName = presetName,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName
        )
    }

    override suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? = withContext(Dispatchers.IO) {
        val decoded = reader.decodeOrientedBitmap(sourceUri.value.toUri()) ?: return@withContext null
        gradeFrameAndSave(
            decoded = decoded,
            grade = grade,
            lutData = lutData,
            presetName = presetName,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName
        )
    }

    private fun gradeFrameAndSave(
        decoded: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? {
        var graded: Bitmap? = null
        var finalBitmap: Bitmap? = null
        return try {
            graded = bitmapGrader.grade(decoded, grade, lutData)
            finalBitmap = SignatureFrameRenderer.applyIfEnabled(
                source = graded,
                config = frameConfig,
                deviceMarketingName = deviceMarketingName,
                presetName = presetName
            )
            saver.saveJpeg(bitmap = finalBitmap, presetSlug = presetName)?.let { MediaUri(it.toString()) }
        } finally {
            if (finalBitmap != null && finalBitmap != graded && finalBitmap != decoded) {
                finalBitmap.recycle()
            }
            if (graded != null && graded != decoded) {
                graded.recycle()
            }
            decoded.recycle()
        }
    }

    override fun createPendingVideoUri(presetSlug: String): MediaUri? =
        saver.createPendingVideoUri(presetSlug)?.let { MediaUri(it.toString()) }

    override fun commitPendingVideo(uri: MediaUri) =
        saver.commitPendingVideo(uri.value.toUri())

    override fun discardPendingVideo(uri: MediaUri) =
        saver.discardPendingUri(uri.value.toUri())
}
