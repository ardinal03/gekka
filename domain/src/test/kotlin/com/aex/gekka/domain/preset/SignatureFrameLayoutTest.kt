package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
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
        assertEquals("KYOTO NIGHT  •  GEKKA", layout.rightText)
    }

    @Test
    fun `polaroid frame uses wider bottom chin and centered preset caption`() {
        val layout = SignatureFrameLayout.compute(
            photoWidth = 3000,
            photoHeight = 4000,
            config = SignatureFrameConfig(enabled = true, style = SignatureFrameStyle.POLAROID),
            deviceMarketingName = "Galaxy A73 5G",
            presetName = "Gold 200"
        )
        assertTrue(layout.bottomBarHeight > layout.photoOffsetY * 3)
        assertEquals("", layout.leftText)
        assertEquals("GOLD 200  •  GEKKA", layout.rightText)
    }

    @Test
    fun `film 35mm frame uses symmetric top and bottom sprocket rails with edge codes`() {
        val layout = SignatureFrameLayout.compute(
            photoWidth = 4000,
            photoHeight = 3000,
            config = SignatureFrameConfig(enabled = true, style = SignatureFrameStyle.FILM_35MM),
            deviceMarketingName = "Galaxy S25 Ultra",
            presetName = "Cinematic 800T"
        )
        assertEquals(layout.photoOffsetY, layout.bottomBarHeight)
        assertEquals("GEKKA 400", layout.leftText)
        assertEquals("36A  •  CINEMATIC 800T", layout.rightText)
    }
}
