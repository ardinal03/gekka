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
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.SignatureFrameLayout
import com.aex.noctis.domain.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Layout geometry is computed in pure `:domain` ([SignatureFrameLayout]).
 */
object SignatureFrameRenderer {

    private const val COLOR_BG_WHITE = 0xFFFAFAFA.toInt()
    private const val COLOR_BG_MATTE_BLACK = 0xFF0B0B0D.toInt()
    private const val COLOR_PRIMARY_LIGHT_BG = 0xFF141416.toInt()
    private const val COLOR_PRIMARY_DARK_BG = 0xFFF5F5F7.toInt()
    private const val COLOR_SECONDARY_LIGHT_BG = 0xFF52525B.toInt()
    private const val COLOR_SECONDARY_DARK_BG = 0xFFA1A1AA.toInt()
    private const val COLOR_ACCENT_AMBER = 0xFFE5A93B.toInt()

    fun applyIfEnabled(
        source: Bitmap,
        config: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String
    ): Bitmap {
        if (!config.enabled) return source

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
        val bgColor = if (isWhite) COLOR_BG_WHITE else COLOR_BG_MATTE_BLACK
        val primaryTextColor = if (isWhite) COLOR_PRIMARY_LIGHT_BG else COLOR_PRIMARY_DARK_BG

        canvas.drawColor(bgColor)
        canvas.drawBitmap(source, layout.photoOffsetX.toFloat(), layout.photoOffsetY.toFloat(), null)

        val barTop = (layout.photoOffsetY + source.height).toFloat()
        val barCenterY = barTop + layout.bottomBarHeight * 0.56f
        val textSizePx = max(20f, layout.bottomBarHeight * 0.24f)
        val marginX = layout.photoOffsetX.toFloat() + max(8f, layout.bottomBarHeight * 0.10f)

        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTextColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
            textAlign = Paint.Align.LEFT
        }

        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isWhite) COLOR_SECONDARY_LIGHT_BG else COLOR_SECONDARY_DARK_BG
            textSize = textSizePx * 0.90f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = 0.10f
            textAlign = Paint.Align.RIGHT
        }

        if (layout.leftText.isNotEmpty()) {
            val dotRadius = textSizePx * 0.22f
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ACCENT_AMBER }
            val dotCx = marginX + dotRadius
            val dotCy = barCenterY - textSizePx * 0.30f
            canvas.drawCircle(dotCx, dotCy, dotRadius, dotPaint)
            canvas.drawText(layout.leftText, dotCx + dotRadius * 2.4f, barCenterY, leftPaint)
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
        presetSlug: String = "noctis",
        quality: Int = 95,
        timestampMs: Long = System.currentTimeMillis()
    ): Uri? {
        val fileName = buildFileName(prefix = "NOCTIS", slug = presetSlug, ext = "jpg", timestampMs = timestampMs)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, NOCTIS_RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            contentResolver.openOutputStream(uri)?.use { stream ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(70, 100), stream)
                if (!ok) error("Gagal kompres JPEG ke MediaStore.")
            } ?: error("OutputStream MediaStore tidak tersedia.")

            val committed = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, committed, null, null)
            uri
        } catch (_: Throwable) {
            contentResolver.delete(uri, null, null)
            null
        }
    }

    fun createPendingVideoUri(
        presetSlug: String = "video",
        timestampMs: Long = System.currentTimeMillis()
    ): Uri? {
        val fileName = buildFileName(prefix = "NOCTIS_VID", slug = presetSlug, ext = "mp4", timestampMs = timestampMs)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, NOCTIS_RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
    }

    fun commitPendingVideo(uri: Uri) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        contentResolver.update(uri, values, null, null)
    }

    fun discardPendingUri(uri: Uri) {
        contentResolver.delete(uri, null, null)
    }

    companion object {
        val NOCTIS_RELATIVE_PATH: String = "${Environment.DIRECTORY_DCIM}/Noctis"

        fun buildFileName(prefix: String, slug: String, ext: String, timestampMs: Long): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
            val safeSlug = slug.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { "look" }
            return "${prefix}_${stamp}_${safeSlug}.$ext"
        }
    }
}

/**
 * Play Store compliant media reader:
 * - [listAppOwnedPhotos] reads Noctis's own DCIM/Noctis captures (requires ZERO storage permissions on Android 12+).
 * - [decodeOrientedBitmap] decodes ANY photo URI returned by Android System Photo Picker (`PickVisualMedia`),
 *   including Stock Samsung Camera 200MP / 100x shots, using AndroidX [ExifInterface].
 */
class GalleryPhotoReader(private val contentResolver: ContentResolver) {

    fun listAppOwnedPhotos(limit: Int = 60): List<GalleryPhotoItem> {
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

            while (cursor.moveToNext() && items.size < limit) {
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
        return items
    }

    fun decodeOrientedBitmap(uri: Uri, maxEdgePx: Int = 4096): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxEdgePx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val orientation = contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        val scale = if (maxOf(raw.width, raw.height) > maxEdgePx) {
            maxEdgePx.toFloat() / maxOf(raw.width, raw.height).toFloat()
        } else {
            1f
        }

        if (degrees == 0f && scale == 1f) return raw

        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (degrees != 0f) postRotate(degrees)
        }
        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed != raw) raw.recycle()
        return transformed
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

    override suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? = withContext(Dispatchers.IO) {
        val decoded = reader.decodeOrientedBitmap(sourceUri.value.toUri()) ?: return@withContext null
        var graded: Bitmap? = null
        var finalBitmap: Bitmap? = null
        try {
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
