package com.aex.gekka.engine.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraSizeSelectorTest {

    @Test
    fun `choosePreviewDimensions prefers 4 to 3 aspect and enforces 1080p quality floor`() {
        val choices = listOf(
            640 to 480,
            1280 to 720,
            1920 to 1080,
            1440 to 1080,
            1920 to 1440,
            4000 to 3000 // exceeds MAX_PREVIEW_EDGE (2560)
        )
        val picked = CameraSizeSelector.choosePreviewDimensions(
            rawChoices = choices,
            targetWidth = 1080,
            targetHeight = 2340
        )
        assertEquals(1920 to 1440, picked)
    }

    @Test
    fun `choosePreviewDimensions falls back to 720p when no 1080p option exists`() {
        val choices = listOf(
            640 to 480,
            960 to 720,
            1280 to 720
        )
        val picked = CameraSizeSelector.choosePreviewDimensions(
            rawChoices = choices,
            targetWidth = 1080,
            targetHeight = 1920
        )
        assertEquals(960 to 720, picked)
    }

    @Test
    fun `choosePreviewDimensions returns 1920x1440 when choices are empty`() {
        assertEquals(
            1920 to 1440,
            CameraSizeSelector.choosePreviewDimensions(
                rawChoices = emptyList(),
                targetWidth = 1080,
                targetHeight = 1920
            )
        )
    }

    @Test
    fun `chooseStillDimensions picks largest area within 4096 edge and falls back cleanly`() {
        val choices = listOf(
            1920 to 1080,
            4000 to 3000,
            4032 to 3024,
            8160 to 6120 // 50MP exceeds MAX_STILL_EDGE (4096)
        )
        assertEquals(4032 to 3024, CameraSizeSelector.chooseStillDimensions(choices))

        val oversizedOnly = listOf(5000 to 3750, 8000 to 6000)
        assertEquals(5000 to 3750, CameraSizeSelector.chooseStillDimensions(oversizedOnly))

        assertEquals(4000 to 3000, CameraSizeSelector.chooseStillDimensions(emptyList()))
    }
}
