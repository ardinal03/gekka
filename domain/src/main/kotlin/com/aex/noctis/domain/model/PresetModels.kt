package com.aex.noctis.domain.model

enum class PresetCategory {
    ANALOG,
    CCD_2000S,
    MODERN,
    CUSTOM
}

/**
 * UI tab taxonomy for the Look Drawer & Gallery Editor:
 * `DAILY_PICKS` (default landing: 5 curated daily picks + user favorites),
 * 3 curated character tabs (`ANALOG`, `CCD_2000S`, `MODERN`),
 * and conditional `CUSTOM` tab (shown when user saves custom presets or imports `.cube` LUTs).
 */
enum class PresetTab {
    DAILY_PICKS,
    ANALOG,
    CCD_2000S,
    MODERN,
    CUSTOM;

    fun filterPresets(all: List<CameraPreset>): List<CameraPreset> = when (this) {
        DAILY_PICKS -> all.filter { it.isDailyPick || it.isFavorite }
        ANALOG -> all.filter { it.category == PresetCategory.ANALOG }
        CCD_2000S -> all.filter { it.category == PresetCategory.CCD_2000S }
        MODERN -> all.filter { it.category == PresetCategory.MODERN }
        CUSTOM -> all.filter { !it.isBuiltIn || it.category == PresetCategory.CUSTOM }
    }

    companion object {
        fun visibleTabs(allPresets: List<CameraPreset>): List<PresetTab> {
            val hasCustom = allPresets.any { !it.isBuiltIn || it.category == PresetCategory.CUSTOM }
            return if (hasCustom) {
                listOf(DAILY_PICKS, ANALOG, CCD_2000S, MODERN, CUSTOM)
            } else {
                listOf(DAILY_PICKS, ANALOG, CCD_2000S, MODERN)
            }
        }

        fun tabForPreset(preset: CameraPreset): PresetTab = when {
            !preset.isBuiltIn || preset.category == PresetCategory.CUSTOM -> CUSTOM
            preset.category == PresetCategory.ANALOG -> ANALOG
            preset.category == PresetCategory.CCD_2000S -> CCD_2000S
            else -> MODERN
        }
    }
}

enum class GrainLevel(val shaderAmount: Float) {
    OFF(0.0f),
    SOFT(NoctisConstants.OpticalFx.GRAIN_SOFT),
    COARSE(NoctisConstants.OpticalFx.GRAIN_COARSE);

    fun next(): GrainLevel = when (this) {
        OFF -> SOFT
        SOFT -> COARSE
        COARSE -> OFF
    }
}

/**
 * Decoupled 3-toggle Optical FX layer (`Grain`, `Glow`, `Date Stamp`) separated from Color LUT grading.
 * Each preset supplies curated auto-pairing defaults; users can override per session with 1 tap.
 */
data class OpticalFxState(
    val grain: GrainLevel = GrainLevel.OFF,
    val glowEnabled: Boolean = false,
    val dateStampEnabled: Boolean = false
) {
    companion object {
        val OFF = OpticalFxState()
    }
}

data class CameraPreset(
    val id: String,
    val name: String,
    val taglineId: String,
    val category: PresetCategory,
    val grade: ColorGradeParams,
    val hardware: HardwareRecipe = HardwareRecipe(),
    val defaultOpticalFx: OpticalFxState = OpticalFxState.OFF,
    val lutAssetPath: String? = null,
    val isBuiltIn: Boolean = true,
    val isDailyPick: Boolean = false,
    val isFavorite: Boolean = false
)

data class ColorGradeParams(
    val exposureBias: Float = 0f,
    val contrast: Float = 1.0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 1.0f,
    val vibrance: Float = 0f,
    val clarity: Float = 0f,
    val grainAmount: Float = 0f,
    val halationAmount: Float = 0f,
    val vignetteAmount: Float = 0f,
    val fadeBlack: Float = 0f
)

data class SimpleTweak(
    val intensity: Float = 1.0f,
    val brightness: Float = 0f,
    val warmth: Float = 0f,
    val clarity: Float = 0f
) {
    fun clamped(): SimpleTweak = SimpleTweak(
        intensity = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1.0f,
        brightness = if (brightness.isFinite()) brightness.coerceIn(-1f, 1f) else 0f,
        warmth = if (warmth.isFinite()) warmth.coerceIn(-1f, 1f) else 0f,
        clarity = if (clarity.isFinite()) clarity.coerceIn(-1f, 1f) else 0f
    )

    companion object {
        val DEFAULT = SimpleTweak()
    }
}

/**
 * Resolved GPU uniform bundle consumed identically by OES live viewfinder,
 * MediaCodec video surface, photo capture, and Gallery Re-Preset Editor.
 */
data class ResolvedShaderGrade(
    val intensity: Float,
    val exposure: Float,
    val contrast: Float,
    val highlights: Float,
    val shadows: Float,
    val warmth: Float,
    val tint: Float,
    val saturation: Float,
    val vibrance: Float,
    val clarity: Float,
    val grain: Float,
    val halation: Float,
    val vignette: Float,
    val fadeBlack: Float,
    val lutAssetPath: String? = null
)

data class HardwareRecipe(
    val preferredLens: LensType? = null,
    val preferredExtension: ExtensionMode = ExtensionMode.AUTO,
    val cameraEvOffset: Int = 0,
    val reduceEdgeSharpening: Boolean = true,
    val preferredVideoFps: Int? = null
)

enum class SignatureFrameStyle {
    CLEAN_WHITE,
    MATTE_BLACK
}

data class SignatureFrameConfig(
    val enabled: Boolean = false,
    val style: SignatureFrameStyle = SignatureFrameStyle.CLEAN_WHITE,
    val showDeviceName: Boolean = true,
    val showPresetName: Boolean = true
)
