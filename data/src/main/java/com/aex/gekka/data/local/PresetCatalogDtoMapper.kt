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

/**
 * Maps between [CameraPreset] domain models and nullable [CameraPresetDto] persistence records,
 * sanitizing non-finite floats, unknown enums, duplicate/built-in/Original IDs, and LUT paths.
 */
internal object PresetCatalogDtoMapper {

    private const val MIN_CAMERA_EV_OFFSET = -12
    private const val MAX_CAMERA_EV_OFFSET = 12
    private val reservedIds: Set<String> =
        BuiltInPresets.ALL.map { it.id }.toSet() + CameraPreset.ORIGINAL_ID

    fun sanitizePreset(
        dto: CameraPresetDto?,
        seenIds: MutableSet<String>,
        lutPathNormalizer: (String) -> String?
    ): CameraPreset? {
        val id = dto?.id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (id in reservedIds || !seenIds.add(id)) return null
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: Storage.DEFAULT_CUSTOM_PRESET_NAME
        val category = parseEnumOrNull<PresetCategory>(dto.category) ?: PresetCategory.CUSTOM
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
            glowStyle = parseEnumOrNull<GlowStyle>(g?.glowStyle) ?: GlowStyle.PRO_MIST,
            highlightRollOff = g?.highlightRollOff.finiteOr(0f),
            skinProtection = g?.skinProtection.finiteOr(0f),
            chromaticAberration = g?.chromaticAberration.finiteOr(0f)
        ).clamped()
        val h = dto.hardware
        val hardware = HardwareRecipe(
            preferredLens = parseEnumOrNull<LensType>(h?.preferredLens),
            preferredExtension = parseEnumOrNull<ExtensionMode>(h?.preferredExtension) ?: ExtensionMode.AUTO,
            cameraEvOffset = (h?.cameraEvOffset ?: 0).coerceIn(MIN_CAMERA_EV_OFFSET, MAX_CAMERA_EV_OFFSET),
            reduceEdgeSharpening = h?.reduceEdgeSharpening ?: true,
            preferredVideoFps = h?.preferredVideoFps?.takeIf { it > 0 }
        )
        val normalizedLut = dto.lutAssetPath?.let(lutPathNormalizer)
        val parsedGrain = parseEnumOrNull<GrainLevel>(dto.defaultGrain) ?: when {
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

    private inline fun <reified E : Enum<E>> parseEnumOrNull(raw: String?): E? {
        if (raw == null) return null
        return try {
            enumValueOf<E>(raw)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun Float?.finiteOr(fallback: Float): Float =
        if (this != null && this.isFinite()) this else fallback
}
