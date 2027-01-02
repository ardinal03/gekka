package com.aex.gekka.domain.model

import com.aex.gekka.domain.camera.FaceMeteringTracker
import com.aex.gekka.domain.camera.FaceMeteringUpdate
import com.aex.gekka.domain.camera.OrganicRawPolicy
import com.aex.gekka.domain.camera.SensorRegion
import com.aex.gekka.domain.preset.SignatureFrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainHardeningModelTests {

    @Test
    fun `ColorGradeParams and ResolvedShaderGrade clamped guard NaN and out of bounds`() {
        val dirtyGrade = ColorGradeParams(
            exposureBias = Float.NaN,
            contrast = 99f,
            saturation = -5f,
            defaultLutIntensity = Float.POSITIVE_INFINITY
        ).clamped()
        assertEquals(0f, dirtyGrade.exposureBias, 0.0001f)
        assertEquals(GekkaConstants.Slider.CONTRAST_MAX, dirtyGrade.contrast, 0.0001f)
        assertEquals(GekkaConstants.Slider.SATURATION_MIN, dirtyGrade.saturation, 0.0001f)
        assertEquals(1.0f, dirtyGrade.defaultLutIntensity, 0.0001f)

        val dirtyResolved = ResolvedShaderGrade(
            intensity = Float.NaN,
            exposure = -99f,
            contrast = Float.NEGATIVE_INFINITY,
            highlights = 5f,
            shadows = -5f,
            warmth = 2f,
            tint = -2f,
            saturation = 10f,
            vibrance = 5f,
            clarity = -5f,
            grain = 9f,
            halation = -1f,
            vignette = 9f,
            fadeBlack = 9f
        ).clamped()
        assertEquals(1.0f, dirtyResolved.intensity, 0.0001f)
        assertEquals(GekkaConstants.Slider.EXPOSURE_MIN, dirtyResolved.exposure, 0.0001f)
        assertEquals(1.0f, dirtyResolved.contrast, 0.0001f)
        assertEquals(GekkaConstants.Slider.GRAIN_MAX, dirtyResolved.grain, 0.0001f)
        assertEquals(0f, dirtyResolved.halation, 0.0001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `VideoRecordingConfig rejects non-positive dimensions or fps`() {
        VideoRecordingConfig(width = 0, height = 1080, fps = 30, withAudio = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `VideoTrimRequest rejects negative startMs`() {
        VideoTrimRequest(MediaUri("content://test"), startMs = -1L, endMs = 1000L, totalDurationMs = 2000L)
    }

    @Test
    fun `SignatureFrameLayout clamps extreme dimensions and strips control chars`() {
        val layout = SignatureFrameLayout.compute(
            photoWidth = Int.MAX_VALUE,
            photoHeight = Int.MAX_VALUE,
            config = SignatureFrameConfig(enabled = true),
            deviceMarketingName = "Galaxy\nS25\tUltra",
            presetName = "Cine\u0007800T"
        )
        assertTrue(layout.outputWidth > SignatureFrameLayout.MAX_PHOTO_DIMENSION_PX)
        assertEquals("GALAXYS25ULTRA", layout.leftText)
        assertTrue(layout.rightText.startsWith("CINE800T"))
    }

    @Test
    fun `FaceMeteringTracker handles backward clock jumps without freezing`() {
        val tracker = FaceMeteringTracker(dwellMs = 400L)
        val sensor = SensorRegion(0, 0, 1000, 1000)
        val face = listOf(SensorRegion(200, 200, 500, 500))

        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(face, sensor, nowMs = 10_000L))
        // Backward clock jump resets dwell anchor safely
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(face, sensor, nowMs = 5_000L))
        val applied = tracker.evaluate(face, sensor, nowMs = 5_500L)
        assertTrue(applied is FaceMeteringUpdate.ApplyRegion)
    }

    @Test
    fun `OrganicRawPolicy rejects NaN or non-positive zoom ratios safely`() {
        assertEquals(1.0f, OrganicRawPolicy.effectiveDigitalZoom(LensType.WIDE, Float.NaN), 0.0001f)
        assertEquals(1.0f, OrganicRawPolicy.effectiveDigitalZoom(LensType.WIDE, -1f), 0.0001f)
        assertFalse(
            OrganicRawPolicy.shouldUseOrganicRaw(
                boost = PhotoSceneBoost.ORGANIC,
                activeLens = LensType.WIDE,
                flashMode = FlashMode.OFF,
                currentZoomRatio = Float.NaN,
                thermalLevel = ThermalLevel.NORMAL,
                supportsRawSensor = true
            )
        )
    }
}
