package com.aex.noctis.domain.repository

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.preset.CubeLutData
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream

/**
 * Domain-owned repository contract (Dependency Inversion Principle).
 * Implemented by `:data` (`LocalPresetRepository`).
 */
interface PresetRepository {
    val presets: StateFlow<List<CameraPreset>>
    val settings: StateFlow<AppSettings>

    fun toggleFavorite(presetId: String)
    fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        lutAssetPath: String? = null
    ): CameraPreset

    fun saveCustomPresetWithFx(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        defaultOpticalFx: OpticalFxState = OpticalFxState.OFF,
        lutAssetPath: String? = null
    ): CameraPreset = saveCustomPreset(name, taglineId, grade, hardware, lutAssetPath)

    fun renameCustomPreset(presetId: String, newName: String): Boolean
    fun deleteCustomPreset(presetId: String): Boolean
    fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset
    fun loadLut(lutAssetPath: String): CubeLutData?
    fun updateSettings(transform: (AppSettings) -> AppSettings)
}
