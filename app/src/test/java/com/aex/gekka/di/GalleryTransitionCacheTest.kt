package com.aex.gekka.di

import com.aex.gekka.domain.model.MediaUri
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryTransitionCacheTest {

    @Test
    fun `evictTransientBitmaps preserves thumb bounds and clears seeds`() {
        val cache = GalleryTransitionCache()
        val uri = MediaUri("content://media/external/images/media/42")
        cache.updateGalleryThumbBounds(10f, 20f, 64f, 74f)
        cache.seedGalleryThumbnail(uri, null)
        cache.seedEditorPreviewSeed(uri, null, isFullPreview = true)

        cache.evictTransientBitmaps()

        assertNull(cache.consumeGallerySeed(uri))
        assertNull(cache.consumeEditorPreviewSeed(uri))
        assertNotNull(cache.readGalleryThumbBounds())
    }

    @Test
    fun `invalid thumb bounds are ignored`() {
        val cache = GalleryTransitionCache()
        cache.updateGalleryThumbBounds(100f, 20f, 64f, 74f)
        assertNull(cache.readGalleryThumbBounds())
    }
}
