package com.aex.gekka.domain.repository

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream

/**
 * Domain-owned repository contract (Dependency Inversion Principle).
 * Implemented by `:data` (`LocalPresetRepository`).
 */
interface PresetRepository {
    val presets: StateFlow<List<CameraPreset>>
    val settings: StateFlow<AppSettings>

    suspend fun toggleFavorite(presetId: String)
    suspend fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        lutAssetPath: String? = null
    ): CameraPreset

    suspend fun saveCustomPresetWithFx(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        defaultOpticalFx: OpticalFxState = OpticalFxState.OFF,
        lutAssetPath: String? = null
    ): CameraPreset

    suspend fun renameCustomPreset(presetId: String, newName: String): Boolean
    suspend fun deleteCustomPreset(presetId: String): Boolean
    suspend fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset
    suspend fun loadLut(lutAssetPath: String): CubeLutData?
    fun updateSettings(transform: (AppSettings) -> AppSettings)
}
