package com.aex.noctis.data.media

import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreSaverTest {

    @Test
    fun `MediaStoreSaver builds clean sanitized filenames`() {
        val name = MediaStoreSaver.buildFileName(
            prefix = "NOCTIS",
            slug = "Kyoto Night #1!",
            ext = "jpg",
            timestampMs = 1_700_000_000_000L
        )
        assertTrue(name.startsWith("NOCTIS_"))
        assertTrue(name.endsWith("_kyoto_night_1.jpg"))
    }
}
