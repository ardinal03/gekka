package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.SignatureFrameConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureFrameLayoutTest {

    @Test
    fun `returns unchanged dimensions when disabled`() {
        val layout = SignatureFrameLayout.compute(
            photoWidth = 4000,
            photoHeight = 3000,
            config = SignatureFrameConfig(enabled = false),
            deviceMarketingName = "Galaxy S25 Ultra",
            presetName = "Kyoto Night"
        )
        assertEquals(4000, layout.outputWidth)
        assertEquals(3000, layout.outputHeight)
        assertEquals(0, layout.bottomBarHeight)
        assertEquals("", layout.leftText)
    }

    @Test
    fun `formats Leica-style device and preset metadata`() {
        val layout = SignatureFrameLayout.compute(
            photoWidth = 4000,
            photoHeight = 3000,
            config = SignatureFrameConfig(enabled = true),
            deviceMarketingName = "Galaxy S25 Ultra",
            presetName = "Kyoto Night"
        )
        assertTrue(layout.outputWidth > 4000)
        assertTrue(layout.outputHeight > 3000)
        assertEquals("GALAXY S25 ULTRA", layout.leftText)
        assertEquals("KYOTO NIGHT  •  NOCTIS", layout.rightText)
    }
}
