package com.aex.gekka.domain.model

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
    SOFT(GekkaConstants.OpticalFx.GRAIN_SOFT),
    COARSE(GekkaConstants.OpticalFx.GRAIN_COARSE);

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
) {
    val isOriginal: Boolean
        get() = id == ORIGINAL_ID

    companion object {
        const val ORIGINAL_ID: String = "gekka_original"

        /**
         * Neutral 1:1 identity preset used by Gallery Photo Editor on fresh open and after
         * "Kembalikan" (Revert), so `Atur` / `Efek` / `Frame` edits never apply hidden color
         * grading or stamp an unintended preset name onto Signature Frame.
         */
        val ORIGINAL = CameraPreset(
            id = ORIGINAL_ID,
            name = "",
            taglineId = "",
            category = PresetCategory.MODERN,
            grade = ColorGradeParams(),
            hardware = HardwareRecipe(),
            defaultOpticalFx = OpticalFxState.OFF,
            lutAssetPath = null,
            isBuiltIn = true,
            isDailyPick = false,
            isFavorite = false
        )
    }
}

/**
 * Optical glow character paired automatically per preset behind the 1-tap Glow toggle:
 * - [EMULSION_RED]: Authentic CineStill / remjet-removed red-orange film halation around bright lights.
 * - [GOLDEN_BLOOM]: Warm sunlit highlight bloom for golden daylight film stocks.
 * - [PRO_MIST]: Neutral dreamy Black Pro-Mist optical diffusion for soft editorial & classic looks.
 * - [NEON_MIST]: Soft violet-cool glow for urban neon night looks.
 */
enum class GlowStyle(val tintR: Float, val tintG: Float, val tintB: Float) {
    EMULSION_RED(1.0f, 0.34f, 0.14f),
    GOLDEN_BLOOM(1.0f, 0.78f, 0.48f),
    PRO_MIST(0.98f, 0.94f, 0.90f),
    NEON_MIST(0.76f, 0.62f, 1.0f)
}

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
    val fadeBlack: Float = 0f,
    val defaultLutIntensity: Float = 1.0f,
    val glowStyle: GlowStyle = GlowStyle.PRO_MIST,
    val highlightRollOff: Float = 0f,
    val skinProtection: Float = 0f,
    val chromaticAberration: Float = 0f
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
    val lutAssetPath: String? = null,
    val glowStyle: GlowStyle = GlowStyle.PRO_MIST,
    val highlightRollOff: Float = 0f,
    val skinProtection: Float = 0f,
    val chromaticAberration: Float = 0f
) {
    val isMonochrome: Boolean
        get() = saturation <= 0.05f

    /** True when the shader pass would produce an exact 1:1 identity copy of the input bitmap. */
    val isNeutralIdentity: Boolean
        get() = lutAssetPath == null &&
            (intensity <= 0.0005f || (
                kotlin.math.abs(exposure) < 0.0005f &&
                    kotlin.math.abs(contrast - 1f) < 0.0005f &&
                    kotlin.math.abs(highlights) < 0.0005f &&
                    kotlin.math.abs(shadows) < 0.0005f &&
                    kotlin.math.abs(warmth) < 0.0005f &&
                    kotlin.math.abs(tint) < 0.0005f &&
                    kotlin.math.abs(saturation - 1f) < 0.0005f &&
                    kotlin.math.abs(vibrance) < 0.0005f &&
                    kotlin.math.abs(clarity) < 0.0005f &&
                    grain <= 0.0005f &&
                    halation <= 0.0005f &&
                    vignette <= 0.0005f &&
                    fadeBlack <= 0.0005f &&
                    highlightRollOff <= 0.0005f &&
                    chromaticAberration <= 0.0005f
                ))
}

data class HardwareRecipe(
    val preferredLens: LensType? = null,
    val preferredExtension: ExtensionMode = ExtensionMode.AUTO,
    val cameraEvOffset: Int = 0,
    val reduceEdgeSharpening: Boolean = true,
    val preferredVideoFps: Int? = null
)

enum class SignatureFrameStyle {
    CLEAN_WHITE,
    MATTE_BLACK,
    POLAROID,
    FILM_35MM
}

data class SignatureFrameConfig(
    val enabled: Boolean = false,
    val style: SignatureFrameStyle = SignatureFrameStyle.CLEAN_WHITE,
    val showDeviceName: Boolean = true,
    val showPresetName: Boolean = true
)
