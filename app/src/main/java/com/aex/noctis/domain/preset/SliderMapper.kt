package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SimpleTweak

/**
 * Maps jargon-free Indonesian user sliders (Kekuatan, Terang/Gelap, Hangat/Dingin, Tajam/Lembut)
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

        val finalExposure = (base.exposureBias + safeTweak.brightness * 0.55f).coerceIn(-1.5f, 1.5f)
        val shadowRecoveryDelta = if (safeTweak.brightness > 0f) safeTweak.brightness * 0.15f else 0f
        val finalShadows = (base.shadows + shadowRecoveryDelta).coerceIn(-1.0f, 1.0f)
        val finalWarmth = (base.warmth + safeTweak.warmth * 0.45f).coerceIn(-1.0f, 1.0f)
        val finalClarity = (base.clarity + safeTweak.clarity * 0.60f).coerceIn(-1.0f, 1.0f)

        return ResolvedShaderGrade(
            intensity = safeTweak.intensity,
            exposure = finalExposure,
            contrast = base.contrast.coerceIn(0.65f, 1.50f),
            highlights = base.highlights.coerceIn(-1.0f, 1.0f),
            shadows = finalShadows,
            warmth = finalWarmth,
            tint = base.tint.coerceIn(-1.0f, 1.0f),
            saturation = base.saturation.coerceIn(0.0f, 1.60f),
            vibrance = base.vibrance.coerceIn(-0.6f, 0.6f),
            clarity = finalClarity,
            grain = base.grainAmount.coerceIn(0.0f, 0.40f),
            halation = base.halationAmount.coerceIn(0.0f, 0.45f),
            vignette = base.vignetteAmount.coerceIn(0.0f, 0.60f),
            fadeBlack = base.fadeBlack.coerceIn(0.0f, 0.20f),
            lutAssetPath = lutAssetPath
        )
    }
}
