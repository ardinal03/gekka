package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GekkaConstants.OpticalFx
import com.aex.gekka.domain.model.GekkaConstants.Slider
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SimpleTweak

/**
 * Maps jargon-free user sliders (`intensity`, `brightness`, `warmth`, `clarity`) and the
 * decoupled Optical FX toggles (`Grain`, `Glow`) onto the base preset's [ColorGradeParams]
 * to produce deterministic GPU shader uniforms.
 */
object SliderMapper {

    fun resolveGrade(
        preset: CameraPreset,
        tweak: SimpleTweak = SimpleTweak.DEFAULT,
        opticalFx: OpticalFxState = preset.defaultOpticalFx
    ): ResolvedShaderGrade = resolveGrade(
        base = preset.grade,
        tweak = tweak,
        lutAssetPath = preset.lutAssetPath,
        opticalFx = opticalFx
    )

    fun resolveGrade(
        base: ColorGradeParams,
        tweak: SimpleTweak = SimpleTweak.DEFAULT,
        lutAssetPath: String? = null,
        opticalFx: OpticalFxState? = null
    ): ResolvedShaderGrade {
        val safeTweak = tweak.clamped()

        val finalExposure = (base.exposureBias.finiteOr(0f) + safeTweak.brightness * Slider.EXPOSURE_SCALE)
            .safeClamp(Slider.EXPOSURE_MIN, Slider.EXPOSURE_MAX, 0f)
        val shadowRecoveryDelta = if (safeTweak.brightness > 0f) {
            safeTweak.brightness * Slider.SHADOW_RECOVERY_SCALE
        } else {
            0f
        }
        val finalShadows = (base.shadows.finiteOr(0f) + shadowRecoveryDelta)
            .safeClamp(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f)
        val finalWarmth = (base.warmth.finiteOr(0f) + safeTweak.warmth * Slider.WARMTH_SCALE)
            .safeClamp(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f)
        val finalClarity = (base.clarity.finiteOr(0f) + safeTweak.clarity * Slider.CLARITY_SCALE)
            .safeClamp(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f)

        val resolvedGrain = if (opticalFx != null) {
            opticalFx.grain.shaderAmount
        } else {
            base.grainAmount
        }.safeClamp(0.0f, Slider.GRAIN_MAX, 0f)

        val resolvedHalation = if (opticalFx != null) {
            if (opticalFx.glowEnabled) {
                maxOf(base.halationAmount.finiteOr(0f), OpticalFx.DEFAULT_GLOW_HALATION)
            } else {
                0.0f
            }
        } else {
            base.halationAmount
        }.safeClamp(0.0f, Slider.HALATION_MAX, 0f)

        val baseIntensity = base.defaultLutIntensity.safeClamp(0.0f, 1.0f, 1.0f)
        val resolvedIntensity = (safeTweak.intensity * baseIntensity).safeClamp(0.0f, 1.0f, 1.0f)

        val resolvedSaturation = base.saturation.safeClamp(Slider.SATURATION_MIN, Slider.SATURATION_MAX, 1.0f)
        val isMonochrome = resolvedSaturation <= 0.05f
        val resolvedRollOff = base.highlightRollOff.safeClamp(0.0f, Slider.HIGHLIGHT_ROLLOFF_MAX, 0f)
        val resolvedSkinProtection = if (isMonochrome) {
            0.0f
        } else {
            base.skinProtection.safeClamp(0.0f, Slider.SKIN_PROTECTION_MAX, 0f)
        }
        val resolvedCa = if (isMonochrome) {
            0.0f
        } else {
            base.chromaticAberration.safeClamp(0.0f, Slider.CHROMATIC_ABERRATION_MAX, 0f)
        }

        return ResolvedShaderGrade(
            intensity = resolvedIntensity,
            exposure = finalExposure,
            contrast = base.contrast.safeClamp(Slider.CONTRAST_MIN, Slider.CONTRAST_MAX, 1.0f),
            highlights = base.highlights.safeClamp(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
            shadows = finalShadows,
            warmth = finalWarmth,
            tint = base.tint.safeClamp(Slider.UNIT_SIGNED_MIN, Slider.UNIT_SIGNED_MAX, 0f),
            saturation = resolvedSaturation,
            vibrance = base.vibrance.safeClamp(Slider.VIBRANCE_MIN, Slider.VIBRANCE_MAX, 0f),
            clarity = finalClarity,
            grain = resolvedGrain,
            halation = resolvedHalation,
            vignette = base.vignetteAmount.safeClamp(0.0f, Slider.VIGNETTE_MAX, 0f),
            fadeBlack = base.fadeBlack.safeClamp(0.0f, Slider.FADE_BLACK_MAX, 0f),
            lutAssetPath = lutAssetPath,
            glowStyle = base.glowStyle,
            highlightRollOff = resolvedRollOff,
            skinProtection = resolvedSkinProtection,
            chromaticAberration = resolvedCa
        )
    }

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

    private fun Float.safeClamp(min: Float, max: Float, fallback: Float): Float =
        if (isFinite()) coerceIn(min, max) else fallback
}
