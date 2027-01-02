package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceTier
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LensSelectionPolicyTest {

    @Test
    fun `discovers full 6 back lenses on Hero Galaxy S25 Ultra`() {
        val lenses = LensSelectionPolicy.discoverBackLenses(
            minZoomRatio = 0.6f,
            maxZoomRatio = 100.0f,
            physicalFocalLengthsMm = listOf(2.2f, 6.3f, 7.9f, 18.6f),
            tier = DeviceTier.HERO_S25_ULTRA
        )
        assertEquals(
            listOf(
                LensType.ULTRAWIDE,
                LensType.WIDE,
                LensType.STREET_1_5X,
                LensType.TELE_3X,
                LensType.PERISCOPE_5X,
                LensType.ZOOM_10X
            ),
            lenses
        )
    }

    @Test
    fun `adapts back lenses cleanly for 2-lens Galaxy Z Flip and gracefully falls back missing 5x`() {
        val flipLenses = LensSelectionPolicy.discoverBackLenses(
            minZoomRatio = 0.5f,
            maxZoomRatio = 4.0f,
            physicalFocalLengthsMm = listOf(1.9f, 5.4f),
            tier = DeviceTier.VERIFIED_GALAXY_FLAGSHIP
        )
        assertTrue(LensType.ULTRAWIDE in flipLenses)
        assertTrue(LensType.WIDE in flipLenses)
        assertFalse(LensType.PERISCOPE_5X in flipLenses)

        val caps = DeviceCameraCapabilities(
            backCameraId = "0",
            frontCameraId = "1",
            minZoomRatio = 0.5f,
            maxZoomRatio = 4.0f,
            availableBackLenses = flipLenses,
            hasFrontCamera = true,
            supportedExtensions = persistentSetOf(ExtensionMode.AUTO, ExtensionMode.HDR)
        )

        val (resolvedLens, resolvedExt) = LensSelectionPolicy.resolveHardwareRecipe(
            recipe = HardwareRecipe(
                preferredLens = LensType.PERISCOPE_5X,
                preferredExtension = ExtensionMode.NIGHT
            ),
            currentLens = LensType.WIDE,
            capabilities = caps
        )
        // Recipe requests 5x + NIGHT -> Flip falls back gracefully to closest lens & AUTO
        assertEquals(flipLenses.last(), resolvedLens)
        assertEquals(ExtensionMode.AUTO, resolvedExt)
    }

    @Test
    fun `sanitizes non-finite or non-positive zoom bounds in discoverBackLenses`() {
        val invalid = LensSelectionPolicy.discoverBackLenses(
            minZoomRatio = 0f,
            maxZoomRatio = Float.NaN
        )
        assertEquals(listOf(LensType.WIDE), invalid)
    }
}
