package com.aex.gekka.data.local

import kotlinx.serialization.Serializable

/**
 * Nullable `kotlinx.serialization` DTOs with defaults so partial or schema-drifted JSON files
 * decode safely without injecting invalid defaults into domain models.
 */
@Serializable
internal data class PresetCatalogSnapshotDto(
    val schemaVersion: Int? = CURRENT_SCHEMA_VERSION,
    val favorites: List<String?>? = null,
    val customPresets: List<CameraPresetDto?>? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

@Serializable
internal data class CameraPresetDto(
    val id: String? = null,
    val name: String? = null,
    val taglineId: String? = null,
    val category: String? = null,
    val grade: ColorGradeParamsDto? = null,
    val hardware: HardwareRecipeDto? = null,
    val defaultGrain: String? = null,
    val defaultGlow: Boolean? = null,
    val lutAssetPath: String? = null,
    val isBuiltIn: Boolean? = null,
    val isFavorite: Boolean? = null
)

@Serializable
internal data class ColorGradeParamsDto(
    val exposureBias: Float? = null,
    val contrast: Float? = null,
    val highlights: Float? = null,
    val shadows: Float? = null,
    val warmth: Float? = null,
    val tint: Float? = null,
    val saturation: Float? = null,
    val vibrance: Float? = null,
    val clarity: Float? = null,
    val grainAmount: Float? = null,
    val halationAmount: Float? = null,
    val vignetteAmount: Float? = null,
    val fadeBlack: Float? = null,
    val defaultLutIntensity: Float? = null,
    val glowStyle: String? = null,
    val highlightRollOff: Float? = null,
    val skinProtection: Float? = null,
    val chromaticAberration: Float? = null
)

@Serializable
internal data class HardwareRecipeDto(
    val preferredLens: String? = null,
    val preferredExtension: String? = null,
    val cameraEvOffset: Int? = null,
    val reduceEdgeSharpening: Boolean? = null,
    val preferredVideoFps: Int? = null
)
