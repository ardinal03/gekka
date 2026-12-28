package com.aex.noctis.domain.camera

import com.aex.noctis.domain.model.ExtensionMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ExposureBiasPolicyTest {

    @Test
    fun `computes -0_3 EV natural baseline dynamically across hardware step sizes`() {
        // Galaxy S25 Ultra (0.1 EV per step) -> -3 steps
        assertEquals(
            -3,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.AUTO,
                presetEvOffset = 0,
                stepEv = 0.1f,
                evRange = -20..20
            )
        )
        // 1/6 EV step hardware -> -2 steps
        assertEquals(
            -2,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.HDR,
                presetEvOffset = 0,
                stepEv = 1f / 6f,
                evRange = -12..12
            )
        )
        // 1/3 EV step hardware -> -1 step
        assertEquals(
            -1,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.BOKEH,
                presetEvOffset = 0,
                stepEv = 1f / 3f,
                evRange = -6..6
            )
        )
    }

    @Test
    fun `skips extra -0_3 EV cut on NIGHT Extension and respects explicit preset offset`() {
        assertEquals(
            0,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.NIGHT,
                presetEvOffset = 0,
                stepEv = 0.1f,
                evRange = -20..20
            )
        )
        assertEquals(
            -2,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.NIGHT,
                presetEvOffset = -2,
                stepEv = 0.1f,
                evRange = -20..20
            )
        )
        // Clamps safely to small hardware ranges
        assertEquals(
            -2,
            ExposureBiasPolicy.computeDefaultEvSteps(
                extensionMode = ExtensionMode.AUTO,
                presetEvOffset = 0,
                stepEv = 0.1f,
                evRange = -2..2
            )
        )
    }
}
