package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GlowStyle
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.preset.BuiltInPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetCatalogDtoMapperTest {

    @Test
    fun `sanitizePreset rejects blank, built-in, original, and duplicate IDs`() {
        val seen = mutableSetOf<String>()
        assertNull(PresetCatalogDtoMapper.sanitizePreset(null, seen) { it })
        assertNull(PresetCatalogDtoMapper.sanitizePreset(CameraPresetDto(id = "   "), seen) { it })
        assertNull(
            PresetCatalogDtoMapper.sanitizePreset(
                CameraPresetDto(id = BuiltInPresets.DEFAULT.id, name = "Hijack"),
                seen
            ) { it }
        )
        assertNull(
            PresetCatalogDtoMapper.sanitizePreset(
                CameraPresetDto(id = CameraPreset.ORIGINAL_ID, name = "Original Hijack"),
                seen
            ) { it }
        )

        val first = PresetCatalogDtoMapper.sanitizePreset(
            CameraPresetDto(id = "custom_1", name = "First"),
            seen
        ) { it }
        val duplicate = PresetCatalogDtoMapper.sanitizePreset(
            CameraPresetDto(id = "custom_1", name = "Duplicate"),
            seen
        ) { it }
        assertNotNull(first)
        assertNull(duplicate)
    }

    @Test
    fun `sanitizePreset clamps out-of-range ColorGradeParams and cameraEvOffset`() {
        val dto = CameraPresetDto(
            id = "custom_clamp",
            name = "Clamped",
            grade = ColorGradeParamsDto(
                exposureBias = 99f,
                contrast = 10f,
                saturation = -5f,
                grainAmount = 9f,
                halationAmount = 9f,
                vignetteAmount = 9f
            ),
            hardware = HardwareRecipeDto(cameraEvOffset = 999)
        )
        val preset = PresetCatalogDtoMapper.sanitizePreset(dto, mutableSetOf()) { it }!!
        assertEquals(1.5f, preset.grade.exposureBias, 1e-6f)
        assertEquals(1.5f, preset.grade.contrast, 1e-6f)
        assertEquals(0f, preset.grade.saturation, 1e-6f)
        assertEquals(0.4f, preset.grade.grainAmount, 1e-6f)
        assertEquals(0.45f, preset.grade.halationAmount, 1e-6f)
        assertEquals(0.6f, preset.grade.vignetteAmount, 1e-6f)
        assertEquals(12, preset.hardware.cameraEvOffset)
    }

    @Test
    fun `sanitizePreset sanitizes non-finite floats, clamps lutIntensity, and falls back unknown enums`() {
        val dto = CameraPresetDto(
            id = "custom_nan",
            name = "  ",
            category = "NOT_A_CATEGORY",
            grade = ColorGradeParamsDto(
                exposureBias = Float.NaN,
                contrast = Float.POSITIVE_INFINITY,
                saturation = Float.NEGATIVE_INFINITY,
                defaultLutIntensity = 2.5f,
                glowStyle = "UNKNOWN_GLOW"
            ),
            hardware = HardwareRecipeDto(
                preferredLens = "UNKNOWN_LENS",
                preferredExtension = "UNKNOWN_EXT",
                preferredVideoFps = -30
            ),
            defaultGrain = "UNKNOWN_GRAIN",
            lutAssetPath = "user_lut.cube"
        )
        val preset = PresetCatalogDtoMapper.sanitizePreset(dto, mutableSetOf()) { "clean_$it" }!!
        assertEquals(0f, preset.grade.exposureBias, 1e-6f)
        assertEquals(1.0f, preset.grade.contrast, 1e-6f)
        assertEquals(1.0f, preset.grade.saturation, 1e-6f)
        assertEquals(1.0f, preset.grade.defaultLutIntensity, 1e-6f)
        assertEquals(GlowStyle.PRO_MIST, preset.grade.glowStyle)
        assertEquals(PresetCategory.CUSTOM, preset.category)
        assertNull(preset.hardware.preferredLens)
        assertEquals(ExtensionMode.AUTO, preset.hardware.preferredExtension)
        assertNull(preset.hardware.preferredVideoFps)
        assertEquals(GrainLevel.OFF, preset.defaultOpticalFx.grain)
        assertEquals("clean_user_lut.cube", preset.lutAssetPath)
    }

    @Test
    fun `toDto and sanitizePreset round-trip custom preset accurately`() {
        val original = CameraPreset(
            id = "custom_rt",
            name = "Kyoto Mono",
            taglineId = "kyoto",
            category = PresetCategory.CUSTOM,
            grade = ColorGradeParams(
                contrast = 1.15f,
                defaultLutIntensity = 0.72f,
                glowStyle = GlowStyle.EMULSION_RED
            ),
            hardware = HardwareRecipe(
                preferredLens = LensType.TELE_3X,
                preferredExtension = ExtensionMode.NIGHT,
                cameraEvOffset = -1,
                reduceEdgeSharpening = true,
                preferredVideoFps = 24
            ),
            defaultOpticalFx = OpticalFxState(
                grain = GrainLevel.COARSE,
                glowEnabled = true,
                dateStampEnabled = true
            ),
            lutAssetPath = "lut_abc.cube",
            isBuiltIn = false,
            isFavorite = true
        )
        val dto = PresetCatalogDtoMapper.toDto(original)
        val restored = PresetCatalogDtoMapper.sanitizePreset(dto, mutableSetOf()) { it }!!
        assertEquals(original.id, restored.id)
        assertEquals(original.name, restored.name)
        assertEquals(original.grade.defaultLutIntensity, restored.grade.defaultLutIntensity, 1e-6f)
        assertEquals(GlowStyle.EMULSION_RED, restored.grade.glowStyle)
        assertEquals(LensType.TELE_3X, restored.hardware.preferredLens)
        assertEquals(24, restored.hardware.preferredVideoFps)
        assertEquals(GrainLevel.COARSE, restored.defaultOpticalFx.grain)
        assertTrue(restored.defaultOpticalFx.glowEnabled)
        assertTrue(restored.isFavorite)
    }
}
