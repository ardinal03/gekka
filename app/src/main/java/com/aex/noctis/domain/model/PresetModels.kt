package com.aex.noctis.domain.model

enum class PresetCategory(val labelId: String) {
    NATURAL("Natural"),
    PORTRAIT("Portrait"),
    FILM("Film"),
    NIGHT("Malam"),
    TRAVEL_FOOD("Travel & Food"),
    VIDEO("Video"),
    BW("Hitam Putih"),
    CUSTOM("Kustom")
}

data class CameraPreset(
    val id: String,
    val name: String,
    val taglineId: String,
    val category: PresetCategory,
    val grade: ColorGradeParams,
    val hardware: HardwareRecipe = HardwareRecipe(),
    val lutAssetPath: String? = null,
    val isBuiltIn: Boolean = true,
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
        intensity = intensity.coerceIn(0f, 1f),
        brightness = brightness.coerceIn(-1f, 1f),
        warmth = warmth.coerceIn(-1f, 1f),
        clarity = clarity.coerceIn(-1f, 1f)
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
