package com.aex.gekka.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreSaverTest {

    @Test
    fun `MediaStoreSaver builds clean sanitized filenames`() {
        val name = MediaStoreSaver.buildFileName(
            prefix = "GEKKA",
            slug = "Kyoto Night #1!",
            ext = "jpg",
            timestampMs = 1_700_000_000_000L
        )
        assertTrue(name.startsWith("GEKKA_"))
        assertTrue(name.endsWith("_kyoto_night_1.jpg"))
    }

    @Test
    fun `empty or punctuation-only slug falls back to default slug`() {
        val name = MediaStoreSaver.buildFileName(
            prefix = "GEKKA",
            slug = "!!!---###",
            ext = "dng",
            timestampMs = 1_700_000_000_123L
        )
        assertTrue(name.endsWith("_123_look.dng"))
    }

    @Test
    fun `oversized slug is bounded to 48 characters and negative timestamps pad cleanly`() {
        val longSlug = "a".repeat(80)
        val name = MediaStoreSaver.buildFileName(
            prefix = "VID",
            slug = longSlug,
            ext = "mp4",
            timestampMs = -5L
        )
        val slugPart = name.substringAfterLast('_').removeSuffix(".mp4")
        assertEquals(48, slugPart.length)
        assertTrue(name.contains("_995_"))
    }
}
