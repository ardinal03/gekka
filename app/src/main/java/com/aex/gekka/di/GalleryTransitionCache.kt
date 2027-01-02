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

    private val cacheLock = Any()

    private var pendingGallerySeed: Pair<MediaUri, Bitmap>? = null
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
        synchronized(cacheLock) {
            pendingGallerySeed = if (bitmap != null && !bitmap.isRecycled) uri to bitmap else null
        }
    }

    fun consumeGallerySeed(uri: MediaUri): Bitmap? = synchronized(cacheLock) {
        val current = pendingGallerySeed ?: return null
        if (current.second.isRecycled) {
            pendingGallerySeed = null
            return null
        }
        if (current.first == uri) {
            pendingGallerySeed = null
            current.second
        } else {
            null
        }
    }

    fun seedEditorPreviewSeed(uri: MediaUri, bitmap: Bitmap?, isFullPreview: Boolean) {
        synchronized(cacheLock) {
            pendingEditorSeed = if (bitmap != null && !bitmap.isRecycled) {
                Triple(uri, bitmap, isFullPreview)
            } else {
                null
            }
        }
    }

    fun consumeEditorPreviewSeed(uri: MediaUri): Pair<Bitmap, Boolean>? = synchronized(cacheLock) {
        val current = pendingEditorSeed ?: return null
        if (current.second.isRecycled) {
            pendingEditorSeed = null
            return null
        }
        if (current.first == uri) {
            pendingEditorSeed = null
            current.second to current.third
        } else {
            null
        }
    }

    fun evictTransientBitmaps() {
        synchronized(cacheLock) {
            pendingGallerySeed = null
            pendingEditorSeed = null
        }
    }
}
