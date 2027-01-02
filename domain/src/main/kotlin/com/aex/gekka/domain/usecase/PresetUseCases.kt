package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import javax.inject.Inject

class ObservePresetsUseCase @Inject constructor(private val repository: PresetRepository) {
    operator fun invoke(): StateFlow<List<CameraPreset>> = repository.presets
}

class ToggleFavoritePresetUseCase @Inject constructor(private val repository: PresetRepository) {
    suspend operator fun invoke(presetId: String) = repository.toggleFavorite(presetId)
}

class SaveCustomPresetUseCase @Inject constructor(private val repository: PresetRepository) {
    suspend operator fun invoke(
        name: String,
        taglineId: String = "",
        basePreset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState = basePreset.defaultOpticalFx
    ): CameraPreset {
        val resolved = SliderMapper.resolveGrade(basePreset, tweak, opticalFx)
        val effectiveIntensity = resolved.intensity.coerceIn(0f, 1f)
        // Preserve exact preview fidelity on reload for both .cube 3D LUTs and Optical FX:
        // when saved at ~0% strength, persist a clean neutral preset; otherwise keep the exact
        // shader parameters and store effectiveIntensity in defaultLutIntensity so reloading at
        // SimpleTweak.DEFAULT (intensity = 1.0) executes bit-for-bit identical shader math.
        val isZeroStrength = effectiveIntensity <= 0.001f
        val bakedGrade = if (isZeroStrength) {
            ColorGradeParams()
        } else {
            ColorGradeParams(
                exposureBias = resolved.exposure,
                contrast = resolved.contrast,
                highlights = resolved.highlights,
                shadows = resolved.shadows,
                warmth = resolved.warmth,
                tint = resolved.tint,
                saturation = resolved.saturation,
                vibrance = resolved.vibrance,
                clarity = resolved.clarity,
                grainAmount = resolved.grain,
                halationAmount = resolved.halation,
                vignetteAmount = resolved.vignette,
                fadeBlack = resolved.fadeBlack,
                defaultLutIntensity = effectiveIntensity,
                glowStyle = resolved.glowStyle,
                highlightRollOff = resolved.highlightRollOff,
                skinProtection = resolved.skinProtection,
                chromaticAberration = resolved.chromaticAberration
            )
        }
        val savedOpticalFx = if (isZeroStrength) {
            OpticalFxState.OFF
        } else {
            opticalFx.copy(dateStampEnabled = false)
        }
        return repository.saveCustomPresetWithFx(
            name = sanitizeUserText(name, MAX_PRESET_NAME_LENGTH),
            taglineId = sanitizeUserText(taglineId, MAX_TAGLINE_LENGTH),
            grade = bakedGrade,
            hardware = basePreset.hardware,
            defaultOpticalFx = savedOpticalFx,
            lutAssetPath = if (isZeroStrength) null else basePreset.lutAssetPath
        )
    }

    suspend fun saveDirect(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        lutAssetPath: String? = null
    ): CameraPreset = repository.saveCustomPreset(
        name = sanitizeUserText(name, MAX_PRESET_NAME_LENGTH),
        taglineId = sanitizeUserText(taglineId, MAX_TAGLINE_LENGTH),
        grade = grade,
        hardware = hardware,
        lutAssetPath = lutAssetPath
    )
}

class RenameCustomPresetUseCase @Inject constructor(private val repository: PresetRepository) {
    suspend operator fun invoke(presetId: String, newName: String): Boolean =
        repository.renameCustomPreset(presetId, sanitizeUserText(newName, MAX_PRESET_NAME_LENGTH))
}

class DeleteCustomPresetUseCase @Inject constructor(private val repository: PresetRepository) {
    suspend operator fun invoke(presetId: String): Boolean = repository.deleteCustomPreset(presetId)
}

class ImportCubeLutUseCase @Inject constructor(private val repository: PresetRepository) {
    suspend operator fun invoke(presetName: String?, inputStream: InputStream): CameraPreset =
        repository.importCubeLutAsPreset(presetName, inputStream)
}

class ResolveShaderGradeUseCase @Inject constructor() {
    operator fun invoke(
        preset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState = preset.defaultOpticalFx
    ): ResolvedShaderGrade = SliderMapper.resolveGrade(preset, tweak, opticalFx)
}

private const val MAX_PRESET_NAME_LENGTH = 48
private const val MAX_TAGLINE_LENGTH = 96

private fun sanitizeUserText(raw: String, maxLength: Int): String = buildString(
    raw.length.coerceAtMost(maxLength)
) {
    for (ch in raw) {
        if (ch !in '\u0000'..'\u001F' && ch != '\u007F') {
            append(ch)
            if (length >= maxLength) break
        }
    }
}.trim()
