package com.aex.noctis.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.NoctisConstants.Storage
import java.io.ByteArrayInputStream

/**
 * Play Store compliant media reader:
 * - Reads Noctis's own DCIM/Noctis captures permission-free on Android 12+.
 * - Decodes any System Photo Picker URI or captured JPEG bytes with full 8-way EXIF orientation support.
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

        try {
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
        } catch (_: Exception) {
            // Gracefully return any items read so far if MediaStore is temporarily unavailable
        }
        return items
    }

    fun decodeOrientedBitmap(uri: Uri, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, safeMaxEdge)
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

            applyOrientationAndScale(raw, orientation, safeMaxEdge)
        }.getOrNull()

    fun decodeOrientedBytes(jpegBytes: ByteArray, maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX): Bitmap? =
        runCatching {
            val safeMaxEdge = maxEdgePx.coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, safeMaxEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOpts) ?: return null
            val orientation = runCatching {
                ExifInterface(ByteArrayInputStream(jpegBytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            applyOrientationAndScale(raw, orientation, safeMaxEdge)
        }.getOrNull()

    private fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
        var sampleSize = 1
        while (maxOf(width / sampleSize, height / sampleSize) > maxEdgePx * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun applyOrientationAndScale(raw: Bitmap, orientation: Int, maxEdgePx: Int): Bitmap {
        val scale = if (maxOf(raw.width, raw.height) > maxEdgePx) {
            maxEdgePx.toFloat() / maxOf(raw.width, raw.height).toFloat()
        } else {
            1f
        }
        val matrix = buildExifMatrix(orientation = orientation, scale = scale)
        if (matrix.isIdentity) return raw

        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed != raw) raw.recycle()
        return transformed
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
