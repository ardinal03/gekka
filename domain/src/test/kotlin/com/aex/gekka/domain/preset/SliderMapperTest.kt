package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.GekkaConstants.OpticalFx
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.SimpleTweak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SliderMapperTest {

    @Test
    fun `default tweak preserves preset grade values and default Optical FX`() {
        val resolved = SliderMapper.resolveGrade(BuiltInPresets.DOCU_NEUTRAL, SimpleTweak.DEFAULT)
        assertEquals(1.0f, resolved.intensity, 0.001f)
        assertEquals(BuiltInPresets.DOCU_NEUTRAL.grade.exposureBias, resolved.exposure, 0.001f)
        assertEquals(BuiltInPresets.DOCU_NEUTRAL.grade.warmth, resolved.warmth, 0.001f)
        assertEquals(BuiltInPresets.DOCU_NEUTRAL.grade.clarity, resolved.clarity, 0.001f)
        assertEquals(0.0f, resolved.grain, 0.001f)
        assertEquals(0.0f, resolved.halation, 0.001f)
    }

    @Test
    fun `decoupled Optical FX toggles override grain and glow cleanly without altering color LUT`() {
        val fx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = true, dateStampEnabled = true)
        val resolved = SliderMapper.resolveGrade(BuiltInPresets.DOCU_NEUTRAL, SimpleTweak.DEFAULT, fx)
        assertEquals(GrainLevel.COARSE.shaderAmount, resolved.grain, 0.001f)
        assertEquals(OpticalFx.DEFAULT_GLOW_HALATION, resolved.halation, 0.001f)

        // Turning glow OFF on Cine 800T zeroes halation cleanly
        val noGlow = SliderMapper.resolveGrade(
            BuiltInPresets.CINE_800T,
            SimpleTweak.DEFAULT,
            OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false)
        )
        assertEquals(0.0f, noGlow.grain, 0.001f)
        assertEquals(0.0f, noGlow.halation, 0.001f)
    }

    @Test
    fun `human sliders apply expected offsets and clamp safely`() {
        val base = ColorGradeParams(exposureBias = 0f, shadows = 0f, warmth = 0f, clarity = 0f)
        val tweak = SimpleTweak(
            intensity = 0.75f,
            brightness = 1.0f,
            warmth = -1.0f,
            clarity = 1.0f
        )

        val resolved = SliderMapper.resolveGrade(base, tweak)
        assertEquals(0.75f, resolved.intensity, 0.001f)
        assertEquals(0.55f, resolved.exposure, 0.001f)
        assertEquals(0.15f, resolved.shadows, 0.001f)
        assertEquals(-0.45f, resolved.warmth, 0.001f)
        assertEquals(0.60f, resolved.clarity, 0.001f)
    }

    @Test
    fun `out-of-range slider inputs are clamped cleanly`() {
        val resolved = SliderMapper.resolveGrade(
            base = ColorGradeParams(warmth = 0.8f, clarity = -0.8f),
            tweak = SimpleTweak(intensity = 2.5f, brightness = -5f, warmth = 5f, clarity = -5f)
        )
        assertEquals(1.0f, resolved.intensity, 0.001f)
        assertTrue(resolved.warmth <= 1.0f)
        assertTrue(resolved.clarity >= -1.0f)
        assertTrue(resolved.exposure >= -1.5f)
    }

    @Test
    fun `defaultLutIntensity scales resolved intensity and ORIGINAL preset stays neutral`() {
        val scaledBase = ColorGradeParams(defaultLutIntensity = 0.4f)
        val resolvedScaled = SliderMapper.resolveGrade(scaledBase, SimpleTweak(intensity = 0.5f))
        assertEquals(0.2f, resolvedScaled.intensity, 0.001f)

        val original = SliderMapper.resolveGrade(CameraPreset.ORIGINAL, SimpleTweak.DEFAULT)
        assertTrue(CameraPreset.ORIGINAL.isOriginal)
        assertEquals(0f, original.exposure, 0.001f)
        assertEquals(1f, original.contrast, 0.001f)
        assertEquals(1f, original.saturation, 0.001f)
        assertEquals(0f, original.grain, 0.001f)
        assertEquals(0f, original.halation, 0.001f)
    }
}
