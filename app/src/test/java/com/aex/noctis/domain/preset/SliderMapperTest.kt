package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.SimpleTweak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SliderMapperTest {

    @Test
    fun `default tweak preserves preset grade values`() {
        val resolved = SliderMapper.resolveGrade(BuiltInPresets.LEICA_NATURAL, SimpleTweak.DEFAULT)
        assertEquals(1.0f, resolved.intensity, 0.001f)
        assertEquals(BuiltInPresets.LEICA_NATURAL.grade.exposureBias, resolved.exposure, 0.001f)
        assertEquals(BuiltInPresets.LEICA_NATURAL.grade.warmth, resolved.warmth, 0.001f)
        assertEquals(BuiltInPresets.LEICA_NATURAL.grade.clarity, resolved.clarity, 0.001f)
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
}
