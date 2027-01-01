package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SceneMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSceneBoostPolicyTest {

    @Test
    fun `exposes night and portrait boosts only when supported in photo mode without flash or pro`() {
        val full = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = false
        )
        assertEquals(
            listOf(PhotoSceneBoost.STANDARD, PhotoSceneBoost.NIGHT, PhotoSceneBoost.PORTRAIT),
            full
        )

        val videoOnly = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.VIDEO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = false
        )
        assertEquals(listOf(PhotoSceneBoost.STANDARD), videoOnly)

        val flashBypass = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.ON,
            hasManualProOverrides = false
        )
        assertEquals(listOf(PhotoSceneBoost.STANDARD), flashBypass)

        val proBypass = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = true
        )
        assertEquals(listOf(PhotoSceneBoost.STANDARD), proBypass)

        val proWithRaw = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = true,
            supportsRawSensor = true
        )
        assertEquals(listOf(PhotoSceneBoost.STANDARD, PhotoSceneBoost.ORGANIC), proWithRaw)

        val fullWithRaw = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = false,
            supportsRawSensor = true
        )
        assertEquals(
            listOf(
                PhotoSceneBoost.STANDARD,
                PhotoSceneBoost.ORGANIC,
                PhotoSceneBoost.NIGHT,
                PhotoSceneBoost.PORTRAIT
            ),
            fullWithRaw
        )

        val frontBypass = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH),
            captureMode = CaptureMode.PHOTO,
            flashMode = FlashMode.OFF,
            hasManualProOverrides = false,
            activeLens = LensType.FRONT
        )
        assertEquals(listOf(PhotoSceneBoost.STANDARD), frontBypass)
    }

    @Test
    fun `cycles cleanly across supported boosts and falls back to standard when unavailable`() {
        val available = listOf(PhotoSceneBoost.STANDARD, PhotoSceneBoost.NIGHT)
        assertEquals(PhotoSceneBoost.NIGHT, PhotoSceneBoostPolicy.nextBoost(PhotoSceneBoost.STANDARD, available))
        assertEquals(PhotoSceneBoost.STANDARD, PhotoSceneBoostPolicy.nextBoost(PhotoSceneBoost.NIGHT, available))
        assertEquals(
            PhotoSceneBoost.STANDARD,
            PhotoSceneBoostPolicy.resolveEffectiveBoost(PhotoSceneBoost.PORTRAIT, available)
        )
    }

    @Test
    fun `triggers warm selfie screen flash on front photo when ON or AUTO in dark scene`() {
        val bright = SceneMetrics(iso = 100, aeBrightness = 0.65f, activeLens = LensType.FRONT)
        val dark = SceneMetrics(iso = 2200, aeBrightness = 0.18f, activeLens = LensType.FRONT)

        assertTrue(
            PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                activeLens = LensType.FRONT,
                captureMode = CaptureMode.PHOTO,
                flashMode = FlashMode.ON,
                metrics = bright
            )
        )
        assertFalse(
            PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                activeLens = LensType.FRONT,
                captureMode = CaptureMode.PHOTO,
                flashMode = FlashMode.AUTO,
                metrics = bright
            )
        )
        assertTrue(
            PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                activeLens = LensType.FRONT,
                captureMode = CaptureMode.PHOTO,
                flashMode = FlashMode.AUTO,
                metrics = dark
            )
        )
        assertFalse(
            PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                activeLens = LensType.FRONT,
                captureMode = CaptureMode.VIDEO,
                flashMode = FlashMode.ON,
                metrics = dark
            )
        )
        assertFalse(
            PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                activeLens = LensType.WIDE,
                captureMode = CaptureMode.PHOTO,
                flashMode = FlashMode.ON,
                metrics = dark
            )
        )
    }
}
