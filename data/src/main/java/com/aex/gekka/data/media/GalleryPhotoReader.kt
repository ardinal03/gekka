package com.aex.gekka.data.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GekkaConstants.Storage

/**
 * Play Store compliant media reader facade:
 * - Reads Gekka's own committed `DCIM/Gekka/` captures permission-free on Android 12+ via
 *   [GalleryMediaStoreQueries].
 * - Probes privacy-safe EXIF, dimensions, and picker-safe timestamps via [GalleryExifMetadataReader].
 * - Decodes 50MP/200MP S25 Ultra photos safely without OOM spikes via [GalleryBitmapDecoder].
 */
public class GalleryPhotoReader(contentResolver: ContentResolver) {

    private val queries = GalleryMediaStoreQueries(contentResolver)
    private val metadataReader = GalleryExifMetadataReader(contentResolver)
    private val bitmapDecoder = GalleryBitmapDecoder(contentResolver, metadataReader)

    public data class ExternalMediaInfo(
        val isVideo: Boolean,
        val width: Int,
        val height: Int,
        val durationMs: Long
    )

    public fun listAppOwnedPhotos(limit: Int = Storage.DEFAULT_GALLERY_LIMIT): List<GalleryPhotoItem> =
        queries.listAppOwnedPhotos(limit)

    public fun deleteAppOwnedPhoto(uri: Uri): Boolean =
        queries.deleteAppOwnedPhoto(uri)

    /**
     * Reads true MIME type (video vs image), upright pixel dimensions, and video duration for
     * external Photo Picker / Share URIs (including `content://media/picker/...` & WhatsApp URIs).
     */
    public fun readExternalMediaInfo(uri: Uri): ExternalMediaInfo =
        metadataReader.readExternalMediaInfo(uri)

    /**
     * Reads true upright pixel dimensions for external photos (EXIF-adjusted `inJustDecodeBounds`)
     * or videos (`MediaMetadataRetriever` rotation-adjusted) without allocating full bitmaps.
     */
    public fun readUprightDimensions(uri: Uri): Pair<Int, Int>? =
        metadataReader.readUprightDimensions(uri)

    public fun readPhotoDateTakenMs(uri: Uri): Long? =
        metadataReader.readPhotoDateTakenMs(uri)

    public fun decodeOrientedBitmap(
        uri: Uri,
        maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX
    ): Bitmap? = bitmapDecoder.decodeOrientedBitmap(uri, maxEdgePx)

    internal fun readSafeExifFromBytes(jpegBytes: ByteArray): SafeExifMetadata? =
        metadataReader.readSafeExifFromBytes(jpegBytes)

    internal fun readSafeExifFromUri(uri: Uri): SafeExifMetadata? =
        metadataReader.readSafeExifFromUri(uri)

    internal fun decodeOrientedBytes(
        jpegBytes: ByteArray,
        maxEdgePx: Int = Storage.DEFAULT_DECODE_MAX_EDGE_PX,
        portraitTargetAspect: Float? = null
    ): Bitmap? = bitmapDecoder.decodeOrientedBytes(jpegBytes, maxEdgePx, portraitTargetAspect)

    public companion object {
        internal fun computeSampleSize(width: Int, height: Int, maxEdgePx: Int): Int =
            GalleryBitmapDecoder.computeSampleSize(width, height, maxEdgePx)
    }
}
