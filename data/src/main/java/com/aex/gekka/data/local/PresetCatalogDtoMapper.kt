package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.GlowStyle
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.preset.BuiltInPresets
import kotlinx.serialization.Serializable

/**
 * Nullable `kotlinx.serialization` DTOs with defaults so partial or schema-drifted JSON files
 * decode safely without injecting invalid defaults into domain models.
 */
@Serializable
internal data class PresetCatalogSnapshotDto(
    val favorites: List<String?>? = null,
    val customPresets: List<CameraPresetDto?>? = null
)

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

/**
 * Maps between [CameraPreset] domain models and nullable [CameraPresetDto] persistence records,
 * sanitizing non-finite floats, unknown enums, duplicate/built-in IDs, and LUT asset paths.
 */
internal object PresetCatalogDtoMapper {

    private val builtInIds: Set<String> = BuiltInPresets.ALL.map { it.id }.toSet()

    fun sanitizePreset(
        dto: CameraPresetDto?,
        seenIds: MutableSet<String>,
        lutPathNormalizer: (String) -> String?
    ): CameraPreset? {
        val id = dto?.id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (id in builtInIds || !seenIds.add(id)) return null
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: Storage.DEFAULT_CUSTOM_PRESET_NAME
        val category = dto.category?.let { raw ->
            runCatching { PresetCategory.valueOf(raw) }.getOrDefault(PresetCategory.CUSTOM)
        } ?: PresetCategory.CUSTOM
        val g = dto.grade
        val grade = ColorGradeParams(
            exposureBias = g?.exposureBias.finiteOr(0f),
            contrast = g?.contrast.finiteOr(1.0f),
            highlights = g?.highlights.finiteOr(0f),
            shadows = g?.shadows.finiteOr(0f),
            warmth = g?.warmth.finiteOr(0f),
            tint = g?.tint.finiteOr(0f),
            saturation = g?.saturation.finiteOr(1.0f),
            vibrance = g?.vibrance.finiteOr(0f),
            clarity = g?.clarity.finiteOr(0f),
            grainAmount = g?.grainAmount.finiteOr(0f),
            halationAmount = g?.halationAmount.finiteOr(0f),
            vignetteAmount = g?.vignetteAmount.finiteOr(0f),
            fadeBlack = g?.fadeBlack.finiteOr(0f),
            defaultLutIntensity = g?.defaultLutIntensity.finiteOr(1.0f).coerceIn(0f, 1f),
            glowStyle = g?.glowStyle?.let { raw ->
                runCatching { GlowStyle.valueOf(raw) }.getOrNull()
            } ?: GlowStyle.PRO_MIST,
            highlightRollOff = g?.highlightRollOff.finiteOr(0f),
            skinProtection = g?.skinProtection.finiteOr(0f),
            chromaticAberration = g?.chromaticAberration.finiteOr(0f)
        )
        val h = dto.hardware
        val hardware = HardwareRecipe(
            preferredLens = h?.preferredLens?.let { raw ->
                runCatching { LensType.valueOf(raw) }.getOrNull()
            },
            preferredExtension = h?.preferredExtension?.let { raw ->
                runCatching { ExtensionMode.valueOf(raw) }.getOrDefault(ExtensionMode.AUTO)
            } ?: ExtensionMode.AUTO,
            cameraEvOffset = h?.cameraEvOffset ?: 0,
            reduceEdgeSharpening = h?.reduceEdgeSharpening ?: true,
            preferredVideoFps = h?.preferredVideoFps?.takeIf { it > 0 }
        )
        val normalizedLut = dto.lutAssetPath?.let(lutPathNormalizer)
        val parsedGrain = dto.defaultGrain?.let { raw ->
            runCatching { GrainLevel.valueOf(raw) }.getOrNull()
        } ?: when {
            grade.grainAmount >= 0.13f -> GrainLevel.COARSE
            grade.grainAmount > 0.005f -> GrainLevel.SOFT
            else -> GrainLevel.OFF
        }
        val parsedGlow = dto.defaultGlow ?: (grade.halationAmount > 0.005f)
        return CameraPreset(
            id = id,
            name = name,
            taglineId = dto.taglineId?.trim().orEmpty(),
            category = category,
            grade = grade,
            hardware = hardware,
            defaultOpticalFx = OpticalFxState(
                grain = parsedGrain,
                glowEnabled = parsedGlow,
                dateStampEnabled = false
            ),
            lutAssetPath = normalizedLut,
            isBuiltIn = false,
            isFavorite = dto.isFavorite ?: false
        )
    }

    fun toDto(preset: CameraPreset): CameraPresetDto = CameraPresetDto(
        id = preset.id,
        name = preset.name,
        taglineId = preset.taglineId,
        category = preset.category.name,
        grade = ColorGradeParamsDto(
            exposureBias = preset.grade.exposureBias,
            contrast = preset.grade.contrast,
            highlights = preset.grade.highlights,
            shadows = preset.grade.shadows,
            warmth = preset.grade.warmth,
            tint = preset.grade.tint,
            saturation = preset.grade.saturation,
            vibrance = preset.grade.vibrance,
            clarity = preset.grade.clarity,
            grainAmount = preset.grade.grainAmount,
            halationAmount = preset.grade.halationAmount,
            vignetteAmount = preset.grade.vignetteAmount,
            fadeBlack = preset.grade.fadeBlack,
            defaultLutIntensity = preset.grade.defaultLutIntensity,
            glowStyle = preset.grade.glowStyle.name,
            highlightRollOff = preset.grade.highlightRollOff,
            skinProtection = preset.grade.skinProtection,
            chromaticAberration = preset.grade.chromaticAberration
        ),
        hardware = HardwareRecipeDto(
            preferredLens = preset.hardware.preferredLens?.name,
            preferredExtension = preset.hardware.preferredExtension.name,
            cameraEvOffset = preset.hardware.cameraEvOffset,
            reduceEdgeSharpening = preset.hardware.reduceEdgeSharpening,
            preferredVideoFps = preset.hardware.preferredVideoFps
        ),
        defaultGrain = preset.defaultOpticalFx.grain.name,
        defaultGlow = preset.defaultOpticalFx.glowEnabled,
        lutAssetPath = preset.lutAssetPath,
        isBuiltIn = false,
        isFavorite = preset.isFavorite
    )

    private fun Float?.finiteOr(fallback: Float): Float =
        if (this != null && this.isFinite()) this else fallback
}
