package com.aex.gekka.di

import android.graphics.Bitmap
import android.graphics.RectF
import com.aex.gekka.domain.model.MediaUri
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ephemeral in-memory handoff cache for seamless circular-reveal transitions and
 * thumbnail/preview bitmap seeding between Camera, Gallery, and Photo Editor Activities.
 */
@Singleton
class GalleryTransitionCache @Inject constructor() {

    @Volatile
    private var pendingGallerySeed: Pair<MediaUri, Bitmap>? = null

    @Volatile
    private var pendingEditorSeed: Triple<MediaUri, Bitmap, Boolean>? = null

    @Volatile
    private var galleryThumbBoundsPx: RectF? = null

    fun updateGalleryThumbBounds(left: Float, top: Float, right: Float, bottom: Float) {
        if (right > left && bottom > top) {
            galleryThumbBoundsPx = RectF(left, top, right, bottom)
        }
    }

    fun readGalleryThumbBounds(): RectF? = galleryThumbBoundsPx?.let { RectF(it) }

    fun seedGalleryThumbnail(uri: MediaUri, bitmap: Bitmap?) {
        pendingGallerySeed = if (bitmap != null && !bitmap.isRecycled) uri to bitmap else null
    }

    fun consumeGallerySeed(uri: MediaUri): Bitmap? {
        val current = pendingGallerySeed
        pendingGallerySeed = null
        return if (current != null && current.first == uri && !current.second.isRecycled) {
            current.second
        } else {
            null
        }
    }

    fun seedEditorPreviewSeed(uri: MediaUri, bitmap: Bitmap?, isFullPreview: Boolean) {
        pendingEditorSeed = if (bitmap != null && !bitmap.isRecycled) {
            Triple(uri, bitmap, isFullPreview)
        } else {
            null
        }
    }

    fun consumeEditorPreviewSeed(uri: MediaUri): Pair<Bitmap, Boolean>? {
        val current = pendingEditorSeed
        pendingEditorSeed = null
        return if (current != null && current.first == uri && !current.second.isRecycled) {
            current.second to current.third
        } else {
            null
        }
    }

    fun evictTransientBitmaps() {
        pendingGallerySeed = null
        pendingEditorSeed = null
    }
}
