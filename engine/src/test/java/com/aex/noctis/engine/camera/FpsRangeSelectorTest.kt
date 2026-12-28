package com.aex.noctis.engine.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FpsRangeSelectorTest {

    private val s25UltraRanges = listOf(
        15..15,
        24..24,
        15..30,
        30..30,
        15..60,
        60..60
    )

    @Test
    fun `prefers fixed 60fps in photo mode on S25 Ultra for silky panning`() {
        assertEquals(60..60, FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = null))
        assertEquals(60..60, FpsRangeSelector.selectBounds(s25UltraRanges, targetFps = 0))
    }

    @Test
    fun `falls back to adaptive 15 to 60 in photo mode when fixed 60 is unavailable`() {
        val adaptiveOnly = listOf(15..30, 30..30, 15..60)
        assertEquals(15..60, FpsRangeSelector.selectBounds(adaptiveOnly, targetFps = null))
    }

    @Test
    fun `falls back to 30fps floor in photo mode on 30fps-capped sensors`() {
        val cappedRanges = listOf(10..30, 15..30, 24..30, 30..30)
        assertEquals(30..30, FpsRangeSelector.selectBounds(cappedRanges, targetFps = null))
    }

    @Test
    fun `returns null when no supported ranges exist`() {
        assertNull(FpsRangeSelector.selectBounds(emptyList(), targetFps = null))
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
