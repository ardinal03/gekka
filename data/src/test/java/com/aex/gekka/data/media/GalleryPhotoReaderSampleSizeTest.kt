package com.aex.gekka.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPhotoReaderSampleSizeTest {

    @Test
    fun `computeSampleSize downsamples S25 Ultra 50MP and 200MP without 190-240MB spikes`() {
        // 12MP flagship photo stays full-res at maxEdgePx = 4096
        assertEquals(1, GalleryPhotoReader.computeSampleSize(4080, 3060, 4096))
        // 50MP S25 Ultra (8160x6120 -> 4080x3060 at sampleSize = 2)
        assertEquals(2, GalleryPhotoReader.computeSampleSize(8160, 6120, 4096))
        // 200MP S25 Ultra (16320x12240 -> 4080x3060 at sampleSize = 4)
        assertEquals(4, GalleryPhotoReader.computeSampleSize(16320, 12240, 4096))
        // 1280px preview decode keeps crisp >=1200px intermediate
        assertEquals(2, GalleryPhotoReader.computeSampleSize(4080, 3060, 1280))
        assertEquals(4, GalleryPhotoReader.computeSampleSize(8160, 6120, 1280))
        assertEquals(8, GalleryPhotoReader.computeSampleSize(16320, 12240, 1280))
    }

    @Test
    fun `computeSampleSize handles zero and tiny dimensions safely`() {
        assertEquals(1, GalleryPhotoReader.computeSampleSize(0, 0, 1280))
        assertEquals(1, GalleryPhotoReader.computeSampleSize(-100, -50, 0))
        assertTrue(GalleryPhotoReader.computeSampleSize(-100, 640, 0) >= 1)
        assertEquals(1, GalleryPhotoReader.computeSampleSize(640, 480, 1280))
    }
}
