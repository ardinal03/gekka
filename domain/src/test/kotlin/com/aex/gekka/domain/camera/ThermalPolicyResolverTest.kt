package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.model.ThermalPolicyResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPolicyResolverTest {

    @Test
    fun `keeps full viewfinder FPS without frame skipping on NORMAL`() {
        val active = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.NORMAL,
            isRecordingVideo = false
        )
        assertEquals(1, active.drawEveryNthFrame)
        assertFalse(active.disablePreviewGlow)
        assertFalse(active.pauseHeavyPreviewFx)
    }

    @Test
    fun `lightens preview shaders on MODERATE and SEVERE while never throttling viewfinder or video FPS`() {
        val moderate = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.MODERATE,
            isRecordingVideo = false
        )
        assertEquals(1, moderate.drawEveryNthFrame)
        assertTrue(moderate.disablePreviewGlow)
        assertFalse(moderate.pauseHeavyPreviewFx)

        val severe = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.SEVERE,
            isRecordingVideo = false
        )
        assertEquals(1, severe.drawEveryNthFrame)
        assertTrue(severe.disablePreviewGlow)
        assertTrue(severe.pauseHeavyPreviewFx)
        assertTrue(severe.showThermalHint)

        val severeVideo = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.SEVERE,
            isRecordingVideo = true
        )
        assertEquals(1, severeVideo.drawEveryNthFrame)
        assertTrue(severeVideo.disablePreviewGlow)
        assertFalse(severeVideo.pauseHeavyPreviewFx)
    }
}
