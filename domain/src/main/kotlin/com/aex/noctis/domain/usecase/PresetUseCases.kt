package com.aex.noctis.domain.usecase

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.preset.SliderMapper
import com.aex.noctis.domain.repository.PresetRepository
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream

class ObservePresetsUseCase(private val repository: PresetRepository) {
    operator fun invoke(): StateFlow<List<CameraPreset>> = repository.presets
}

class ToggleFavoritePresetUseCase(private val repository: PresetRepository) {
    operator fun invoke(presetId: String) = repository.toggleFavorite(presetId)
}

class SaveCustomPresetUseCase(private val repository: PresetRepository) {
    operator fun invoke(
        name: String,
        taglineId: String = "",
        basePreset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState = basePreset.defaultOpticalFx
    ): CameraPreset {
        val resolved = SliderMapper.resolveGrade(basePreset, tweak, opticalFx)
        val alpha = resolved.intensity.coerceIn(0f, 1f)
        // Bake user's "Kekuatan" (intensity) slider linearly from neutral identity into ColorGradeParams
        val bakedGrade = ColorGradeParams(
            exposureBias = resolved.exposure * alpha,
            contrast = 1.0f + (resolved.contrast - 1.0f) * alpha,
            highlights = resolved.highlights * alpha,
            shadows = resolved.shadows * alpha,
            warmth = resolved.warmth * alpha,
            tint = resolved.tint * alpha,
            saturation = 1.0f + (resolved.saturation - 1.0f) * alpha,
            vibrance = resolved.vibrance * alpha,
            clarity = resolved.clarity * alpha,
            grainAmount = resolved.grain * alpha,
            halationAmount = resolved.halation * alpha,
            vignetteAmount = resolved.vignette * alpha,
            fadeBlack = resolved.fadeBlack * alpha
        )
        return repository.saveCustomPresetWithFx(
            name = name,
            taglineId = taglineId,
            grade = bakedGrade,
            hardware = basePreset.hardware,
            defaultOpticalFx = opticalFx.copy(dateStampEnabled = false),
            lutAssetPath = basePreset.lutAssetPath
        )
    }

    fun saveDirect(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        lutAssetPath: String? = null
    ): CameraPreset = repository.saveCustomPreset(name, taglineId, grade, hardware, lutAssetPath)
}

class RenameCustomPresetUseCase(private val repository: PresetRepository) {
    operator fun invoke(presetId: String, newName: String): Boolean =
        repository.renameCustomPreset(presetId, newName)
}

class DeleteCustomPresetUseCase(private val repository: PresetRepository) {
    operator fun invoke(presetId: String): Boolean = repository.deleteCustomPreset(presetId)
}

class ImportCubeLutUseCase(private val repository: PresetRepository) {
    operator fun invoke(presetName: String?, inputStream: InputStream): CameraPreset =
        repository.importCubeLutAsPreset(presetName, inputStream)
}

class ResolveShaderGradeUseCase {
    operator fun invoke(
        preset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState = preset.defaultOpticalFx
    ): ResolvedShaderGrade = SliderMapper.resolveGrade(preset, tweak, opticalFx)
}
