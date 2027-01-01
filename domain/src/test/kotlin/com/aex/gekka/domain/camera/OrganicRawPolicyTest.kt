package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.ThermalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganicRawPolicyTest {

    @Test
    fun `shouldUseOrganicRaw respects boost, sensor capability, lens, flash, zoom, and thermal`() {
        assertTrue(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 1.5f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
        assertTrue(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.ZOOM_10X,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 10.0f,
                thermalLevel = ThermalLevel.MODERATE,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.STANDARD,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 1.0f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.FRONT,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 1.0f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.AUTO,
                currentZoomRatio = 1.0f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 2.5f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 1.0f,
                thermalLevel = ThermalLevel.SEVERE,
                supportsRawSensor = true
            )
        )
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = 1.0f,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = false
            )
        )
    }

    @Test
    fun `resolveBurstFrameCount adapts to ISO, thermal level, and low-memory pressure`() {
        assertEquals(1, OrganicRawPolicy.resolveBurstFrameCount(100, ThermalLevel.NORMAL))
        assertEquals(1, OrganicRawPolicy.resolveBurstFrameCount(250, ThermalLevel.NORMAL))
        assertEquals(3, OrganicRawPolicy.resolveBurstFrameCount(251, ThermalLevel.NORMAL))
        assertEquals(3, OrganicRawPolicy.resolveBurstFrameCount(800, ThermalLevel.NORMAL))
        assertEquals(5, OrganicRawPolicy.resolveBurstFrameCount(801, ThermalLevel.NORMAL))

        assertEquals(3, OrganicRawPolicy.resolveBurstFrameCount(1600, ThermalLevel.MODERATE))
        assertEquals(1, OrganicRawPolicy.resolveBurstFrameCount(1600, ThermalLevel.SEVERE))
        assertEquals(1, OrganicRawPolicy.resolveBurstFrameCount(1600, ThermalLevel.NORMAL, isLowMemory = true))
    }
}
