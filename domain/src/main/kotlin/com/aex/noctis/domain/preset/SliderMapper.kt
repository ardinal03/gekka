package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.NoctisConstants.Slider
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SimpleTweak

/**
 * Maps jargon-free user sliders (intensity, brightness, warmth, clarity)
 * onto the base preset's ColorGradeParams to produce deterministic GPU shader uniforms.
 */
object SliderMapper {

    fun resolveGrade(
        preset: CameraPreset,
        tweak: SimpleTweak = SimpleTweak.DEFAULT
    ): ResolvedShaderGrade = resolveGrade(
        base = preset.grade,
        tweak = tweak,
        lutAssetPath = preset.lutAssetPath
    )

    fun resolveGrade(
        base: ColorGradeParams,
        tweak: SimpleTweak = SimpleTweak.DEFAULT,
        lutAssetPath: String? = null
    ): ResolvedShaderGrade {
        val safeTweak = tweak.clamped()

        val finalExposure = (base.exposureBias + safeTweak.brightness * Slider.EXPOSURE_SCALE)
            .coerceIn(Slider.EXPOSURE_MIN, Slider.EXPOSURE_MAX)
        val shadowRecoveryDelta = if (safeTweak.brightness > 0f) {
            safeTweak.brightness * Slider.SHADOW_RECOVERY_SCALE
        } else {
            0f
        }
        val finalShadows = (base.shadows + shadowRecoveryDelta)
            .coerceIn(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX)
        val finalWarmth = (base.warmth + safeTweak.warmth * Slider.WARMTH_SCALE)
            .coerceIn(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX)
        val finalClarity = (base.clarity + safeTweak.clarity * Slider.CLARITY_SCALE)
            .coerceIn(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX)

        return ResolvedShaderGrade(
            intensity = safeTweak.intensity,
            exposure = finalExposure,
            contrast = base.contrast.coerceIn(Slider.CONTRAST_MIN, Slider.CONTRAST_MAX),
            highlights = base.highlights.coerceIn(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX),
            shadows = finalShadows,
            warmth = finalWarmth,
            tint = base.tint.coerceIn(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX),
            saturation = base.saturation.coerceIn(Slider.SATURATION_MIN, Slider.SATURATION_MAX),
            vibrance = base.vibrance.coerceIn(Slider.VIBRANCE_MIN, Slider.VIBRANCE_MAX),
            clarity = finalClarity,
            grain = base.grainAmount.coerceIn(0.0f, Slider.GRAIN_MAX),
            halation = base.halationAmount.coerceIn(0.0f, Slider.HALATION_MAX),
            vignette = base.vignetteAmount.coerceIn(0.0f, Slider.VIGNETTE_MAX),
            fadeBlack = base.fadeBlack.coerceIn(0.0f, Slider.FADE_BLACK_MAX),
            lutAssetPath = lutAssetPath
        )
    }
}
