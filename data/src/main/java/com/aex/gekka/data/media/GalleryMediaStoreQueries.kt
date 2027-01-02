package com.aex.gekka.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.MediaUri
import timber.log.Timber
import java.lang.SecurityException

/**
 * Scoped MediaStore query and deletion helper for app-owned captures under `DCIM/Gekka/`.
 */
internal class GalleryMediaStoreQueries(private val contentResolver: ContentResolver) {

    private data class IndexedGalleryItem(
        val dateAddedSec: Long,
        val item: GalleryPhotoItem
    )

    fun listAppOwnedPhotos(limit: Int = Storage.DEFAULT_GALLERY_LIMIT): List<GalleryPhotoItem> {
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

    fun deleteAppOwnedPhoto(uri: Uri): Boolean = runCatching {
        contentResolver.delete(uri, null, null) > 0
    }.getOrDefault(false)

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
        } catch (e: SecurityException) {
            Timber.w(e, "MediaStore image query denied; returning %d items", items.size)
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "MediaStore image query failed; returning %d items", items.size)
        } catch (e: IllegalStateException) {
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
        } catch (e: SecurityException) {
            Timber.w(e, "MediaStore video query denied; returning %d items", items.size)
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "MediaStore video query failed; returning %d items", items.size)
        } catch (e: IllegalStateException) {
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
}
