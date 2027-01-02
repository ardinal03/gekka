package com.aex.gekka.domain.model

import com.aex.gekka.domain.model.GekkaConstants.Slider

/**
 * Optical glow character paired automatically per preset behind the 1-tap Glow toggle:
 * - [EMULSION_RED]: Authentic CineStill / remjet-removed red-orange film halation around bright lights.
 * - [GOLDEN_BLOOM]: Warm sunlit highlight bloom for golden daylight film stocks.
 * - [PRO_MIST]: Neutral dreamy Black Pro-Mist optical diffusion for soft editorial & classic looks.
 * - [NEON_MIST]: Soft violet-cool glow for urban neon night looks.
 */
enum class GlowStyle(val tintR: Float, val tintG: Float, val tintB: Float) {
    EMULSION_RED(1.0f, 0.34f, 0.14f),
    GOLDEN_BLOOM(1.0f, 0.78f, 0.48f),
    PRO_MIST(0.98f, 0.94f, 0.90f),
    NEON_MIST(0.76f, 0.62f, 1.0f)
}

data class ColorGradeParams(
    val exposureBias: Float = 0f,
    val contrast: Float = 1.0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 1.0f,
    val vibrance: Float = 0f,
    val clarity: Float = 0f,
    val grainAmount: Float = 0f,
    val halationAmount: Float = 0f,
    val vignetteAmount: Float = 0f,
    val fadeBlack: Float = 0f,
    val defaultLutIntensity: Float = 1.0f,
    val glowStyle: GlowStyle = GlowStyle.PRO_MIST,
    val highlightRollOff: Float = 0f,
    val skinProtection: Float = 0f,
    val chromaticAberration: Float = 0f
) {
    fun clamped(): ColorGradeParams = ColorGradeParams(
        exposureBias = finiteCoerce(exposureBias, Slider.EXPOSURE_MIN, Slider.EXPOSURE_MAX, 0f),
        contrast = finiteCoerce(contrast, Slider.CONTRAST_MIN, Slider.CONTRAST_MAX, 1.0f),
        highlights = finiteCoerce(highlights, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        shadows = finiteCoerce(shadows, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        warmth = finiteCoerce(warmth, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        tint = finiteCoerce(tint, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        saturation = finiteCoerce(saturation, Slider.SATURATION_MIN, Slider.SATURATION_MAX, 1.0f),
        vibrance = finiteCoerce(vibrance, Slider.VIBRANCE_MIN, Slider.VIBRANCE_MAX, 0f),
        clarity = finiteCoerce(clarity, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        grainAmount = finiteCoerce(grainAmount, 0f, Slider.GRAIN_MAX, 0f),
        halationAmount = finiteCoerce(halationAmount, 0f, Slider.HALATION_MAX, 0f),
        vignetteAmount = finiteCoerce(vignetteAmount, 0f, Slider.VIGNETTE_MAX, 0f),
        fadeBlack = finiteCoerce(fadeBlack, 0f, Slider.FADE_BLACK_MAX, 0f),
        defaultLutIntensity = finiteCoerce(defaultLutIntensity, 0f, 1f, 1.0f),
        glowStyle = glowStyle,
        highlightRollOff = finiteCoerce(highlightRollOff, 0f, Slider.HIGHLIGHT_ROLLOFF_MAX, 0f),
        skinProtection = finiteCoerce(skinProtection, 0f, Slider.SKIN_PROTECTION_MAX, 0f),
        chromaticAberration = finiteCoerce(chromaticAberration, 0f, Slider.CHROMATIC_ABERRATION_MAX, 0f)
    )
}

data class SimpleTweak(
    val intensity: Float = 1.0f,
    val brightness: Float = 0f,
    val warmth: Float = 0f,
    val clarity: Float = 0f
) {
    fun clamped(): SimpleTweak = SimpleTweak(
        intensity = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1.0f,
        brightness = if (brightness.isFinite()) brightness.coerceIn(-1f, 1f) else 0f,
        warmth = if (warmth.isFinite()) warmth.coerceIn(-1f, 1f) else 0f,
        clarity = if (clarity.isFinite()) clarity.coerceIn(-1f, 1f) else 0f
    )

    companion object {
        val DEFAULT = SimpleTweak()
    }
}

/**
 * Resolved GPU uniform bundle consumed identically by OES live viewfinder,
 * MediaCodec video surface, photo capture, and Gallery Re-Preset Editor.
 */
data class ResolvedShaderGrade(
    val intensity: Float,
    val exposure: Float,
    val contrast: Float,
    val highlights: Float,
    val shadows: Float,
    val warmth: Float,
    val tint: Float,
    val saturation: Float,
    val vibrance: Float,
    val clarity: Float,
    val grain: Float,
    val halation: Float,
    val vignette: Float,
    val fadeBlack: Float,
    val lutAssetPath: String? = null,
    val glowStyle: GlowStyle = GlowStyle.PRO_MIST,
    val highlightRollOff: Float = 0f,
    val skinProtection: Float = 0f,
    val chromaticAberration: Float = 0f
) {
    val isMonochrome: Boolean
        get() = saturation <= 0.05f

    /** True when the shader pass would produce an exact 1:1 identity copy of the input bitmap. */
    val isNeutralIdentity: Boolean
        get() = lutAssetPath == null &&
            (intensity <= 0.0005f || (
                kotlin.math.abs(exposure) < 0.0005f &&
                    kotlin.math.abs(contrast - 1f) < 0.0005f &&
                    kotlin.math.abs(highlights) < 0.0005f &&
                    kotlin.math.abs(shadows) < 0.0005f &&
                    kotlin.math.abs(warmth) < 0.0005f &&
                    kotlin.math.abs(tint) < 0.0005f &&
                    kotlin.math.abs(saturation - 1f) < 0.0005f &&
                    kotlin.math.abs(vibrance) < 0.0005f &&
                    kotlin.math.abs(clarity) < 0.0005f &&
                    grain <= 0.0005f &&
                    halation <= 0.0005f &&
                    vignette <= 0.0005f &&
                    fadeBlack <= 0.0005f &&
                    highlightRollOff <= 0.0005f &&
                    chromaticAberration <= 0.0005f
                ))

    fun clamped(): ResolvedShaderGrade = copy(
        intensity = finiteCoerce(intensity, 0f, 1f, 1.0f),
        exposure = finiteCoerce(exposure, Slider.EXPOSURE_MIN, Slider.EXPOSURE_MAX, 0f),
        contrast = finiteCoerce(contrast, Slider.CONTRAST_MIN, Slider.CONTRAST_MAX, 1.0f),
        highlights = finiteCoerce(highlights, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        shadows = finiteCoerce(shadows, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        warmth = finiteCoerce(warmth, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        tint = finiteCoerce(tint, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        saturation = finiteCoerce(saturation, Slider.SATURATION_MIN, Slider.SATURATION_MAX, 1.0f),
        vibrance = finiteCoerce(vibrance, Slider.VIBRANCE_MIN, Slider.VIBRANCE_MAX, 0f),
        clarity = finiteCoerce(clarity, Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
        grain = finiteCoerce(grain, 0f, Slider.GRAIN_MAX, 0f),
        halation = finiteCoerce(halation, 0f, Slider.HALATION_MAX, 0f),
        vignette = finiteCoerce(vignette, 0f, Slider.VIGNETTE_MAX, 0f),
        fadeBlack = finiteCoerce(fadeBlack, 0f, Slider.FADE_BLACK_MAX, 0f),
        highlightRollOff = finiteCoerce(highlightRollOff, 0f, Slider.HIGHLIGHT_ROLLOFF_MAX, 0f),
        skinProtection = finiteCoerce(skinProtection, 0f, Slider.SKIN_PROTECTION_MAX, 0f),
        chromaticAberration = finiteCoerce(chromaticAberration, 0f, Slider.CHROMATIC_ABERRATION_MAX, 0f)
    )
}

private fun finiteCoerce(value: Float, min: Float, max: Float, fallback: Float): Float =
    if (value.isFinite()) value.coerceIn(min, max) else fallback
