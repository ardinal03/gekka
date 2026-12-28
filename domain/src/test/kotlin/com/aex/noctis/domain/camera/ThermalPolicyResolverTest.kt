package com.aex.noctis.domain.camera

import com.aex.noctis.domain.model.ThermalLevel
import com.aex.noctis.domain.model.ThermalPolicyResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPolicyResolverTest {

    @Test
    fun `drops preview draw rate on 10s idle while staying full power when active`() {
        val active = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.NORMAL,
            isIdle = false,
            isRecordingVideo = false
        )
        assertEquals(1, active.drawEveryNthFrame)
        assertFalse(active.disablePreviewGlow)
        assertFalse(active.pauseHeavyPreviewFx)

        val idle = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.NORMAL,
            isIdle = true,
            isRecordingVideo = false
        )
        assertEquals(4, idle.drawEveryNthFrame)
        assertFalse(idle.disablePreviewGlow)
    }

    @Test
    fun `throttles preview glow on MODERATE and heavy preview FX on SEVERE while protecting video FPS`() {
        val moderate = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.MODERATE,
            isIdle = false,
            isRecordingVideo = false
        )
        assertEquals(2, moderate.drawEveryNthFrame)
        assertTrue(moderate.disablePreviewGlow)
        assertFalse(moderate.pauseHeavyPreviewFx)

        val severe = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.SEVERE,
            isIdle = false,
            isRecordingVideo = false
        )
        assertEquals(3, severe.drawEveryNthFrame)
        assertTrue(severe.disablePreviewGlow)
        assertTrue(severe.pauseHeavyPreviewFx)
        assertTrue(severe.showThermalHint)

        // Video recording NEVER skips frames even under thermal load
        val severeVideo = ThermalPolicyResolver.resolve(
            thermalLevel = ThermalLevel.SEVERE,
            isIdle = true,
            isRecordingVideo = true
        )
        assertEquals(1, severeVideo.drawEveryNthFrame)
        assertTrue(severeVideo.disablePreviewGlow)
        assertFalse(severeVideo.pauseHeavyPreviewFx)
    }
}
