package com.aex.gekka.engine.video

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoEncoderSelectorTest {

    @Test
    fun `normalizeRightAngle rounds arbitrary angles to nearest 90 degree step`() {
        assertEquals(0, VideoEncoderSelector.normalizeRightAngle(0))
        assertEquals(90, VideoEncoderSelector.normalizeRightAngle(90))
        assertEquals(270, VideoEncoderSelector.normalizeRightAngle(-90))
        assertEquals(90, VideoEncoderSelector.normalizeRightAngle(45))
        assertEquals(180, VideoEncoderSelector.normalizeRightAngle(180 + 360))
    }

    @Test
    fun `buildCandidates produces ordered 4K and 1080p step-down down to 720p30`() {
        val candidates = VideoEncoderSelector.buildCandidates(reqW = 2160, reqH = 3840, reqFps = 60)
        assertEquals(
            listOf(
                Triple(2160, 3840, 60),
                Triple(2160, 3840, 30),
                Triple(1080, 1920, 60),
                Triple(1080, 1920, 30),
                Triple(720, 1280, 30)
            ),
            candidates
        )
    }

    @Test
    fun `buildCandidates deduplicates when already at 720p30`() {
        val candidates = VideoEncoderSelector.buildCandidates(reqW = 720, reqH = 1280, reqFps = 30)
        assertEquals(listOf(Triple(720, 1280, 30)), candidates)
    }
}
