package com.aex.noctis.domain.usecase

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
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
        taglineId: String = "Preset racikan pribadi",
        basePreset: CameraPreset,
        tweak: SimpleTweak
    ): CameraPreset {
        val resolved = SliderMapper.resolveGrade(basePreset, tweak)
        val bakedGrade = ColorGradeParams(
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
            fadeBlack = resolved.fadeBlack
        )
        return repository.saveCustomPreset(
            name = name,
            taglineId = taglineId,
            grade = bakedGrade,
            hardware = basePreset.hardware,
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
    operator fun invoke(preset: CameraPreset, tweak: SimpleTweak): ResolvedShaderGrade =
        SliderMapper.resolveGrade(preset, tweak)
}
