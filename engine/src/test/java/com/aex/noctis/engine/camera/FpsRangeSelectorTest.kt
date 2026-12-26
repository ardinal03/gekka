package com.aex.noctis.engine.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FpsRangeSelectorTest {

    private val s25UltraRanges = listOf(
        15..30,
        24..24,
        24..30,
        30..30,
        30..60,
        60..60
    )

    @Test
    fun `returns null in photo mode so auto exposure can drop shutter speed`() {
        assertNull(FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = null))
        assertNull(FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = 0))
    }

    @Test
    fun `prefers fixed 60fps range when available for 60fps video`() {
        assertEquals(60..60, FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = 60))
    }

    @Test
    fun `prefers fixed 30fps range when available for 30fps video`() {
        assertEquals(30..30, FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = 30))
    }

    @Test
    fun `falls back to variable 30 to 60 when fixed 60 is unavailable`() {
        val tier2Ranges = listOf(15..30, 30..30, 15..60, 30..60)
        assertEquals(30..60, FpsRangeSelector.selectBounds(tier2Ranges, targetFps = 60))
    }

    @Test
    fun `falls back gracefully to 30fps on 30fps-capped sensors`() {
        val cappedRanges = listOf(10..30, 15..30, 30..30)
        assertEquals(30..30, FpsRangeSelector.selectBounds(cappedRanges, targetFps = 60))
    }
}
