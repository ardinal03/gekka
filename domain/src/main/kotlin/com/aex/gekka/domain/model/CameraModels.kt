package com.aex.gekka.domain.model

enum class LensType(val pillLabel: String, val nominalZoom: Float) {
    ULTRAWIDE("0.6x", 0.6f),
    WIDE("1x", 1.0f),
    STREET_1_5X("1.5x", 1.5f),
    TELE_3X("3x", 3.0f),
    PERISCOPE_5X("5x", 5.0f),
    ZOOM_10X("10x", 10.0f),
    FRONT("Selfie", 1.0f)
}

enum class CaptureMode {
    PHOTO,
    VIDEO
}

enum class ExtensionMode {
    AUTO,
    NIGHT,
    BOKEH,
    HDR
}

/**
 * Beginner-friendly hardware scene boost mapped to Camera2 Extensions (`Standar / Malam / Potret`).
 */
enum class PhotoSceneBoost(val extensionMode: ExtensionMode) {
    STANDARD(ExtensionMode.AUTO),
    ORGANIC(ExtensionMode.AUTO),
    NIGHT(ExtensionMode.NIGHT),
    PORTRAIT(ExtensionMode.BOKEH)
}

enum class DeviceTier {
    HERO_S25_ULTRA,
    VERIFIED_GALAXY_FLAGSHIP,
    STANDARD_ANDROID
}

data class DeviceIdentity(
    val manufacturer: String,
    val modelCode: String,
    val marketingName: String,
    val tier: DeviceTier,
    val applySamsungOverSharpenMitigation: Boolean
) {
    val isStandardFallback: Boolean
        get() = tier == DeviceTier.STANDARD_ANDROID
}

data class SceneMetrics(
    val iso: Int = 100,
    val aeBrightness: Float = 0.5f,
    val faceCount: Int = 0,
    val largestFaceAreaRatio: Float = 0f,
    val focusDistanceDiopters: Float = 0.5f,
    val currentZoomRatio: Float = 1.0f,
    val activeLens: LensType = LensType.WIDE
)

enum class SmartHintType {
    ENABLE_FLASH_PARTY,
    CONCERT_5X,
    MACRO_ULTRAWIDE,
    PORTRAIT_3X,
    PORTRAIT_SOFT,
    LOW_LIGHT_NIGHT,
    BOOST_NIGHT_MODE,
    BOOST_PORTRAIT_BLUR,
    HOLD_STEADY_LOW_LIGHT
}

sealed interface SmartHintAction {
    data object EnableFlash : SmartHintAction
    data class ApplyPreset(val presetId: String) : SmartHintAction
    data class SwitchLens(val lens: LensType) : SmartHintAction
    data class SwitchLensAndPreset(val lens: LensType, val presetId: String) : SmartHintAction
    data class EnableSceneBoost(val boost: PhotoSceneBoost) : SmartHintAction
    data object Acknowledge : SmartHintAction
}

data class SmartHint(
    val id: String,
    val type: SmartHintType,
    val action: SmartHintAction
)

data class ProOverrides(
    val enabled: Boolean = false,
    val iso: Int? = null,
    val shutterTimeNanos: Long? = null,
    val manualFocusDiopters: Float? = null,
    val whiteBalanceKelvin: Int? = null
)

/**
 * Result of an Organic RAW capture: primary sRGB JPEG bytes (ready for `ShaderSources.kt` grading)
 * plus optional `.DNG` bytes when `AppSettings.saveOrganicDng` is enabled.
 */
data class OrganicCaptureResult(
    val jpegBytes: ByteArray,
    val dngBytes: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OrganicCaptureResult) return false
        return jpegBytes.contentEquals(other.jpegBytes) &&
            ((dngBytes == null && other.dngBytes == null) ||
                (dngBytes != null && other.dngBytes != null && dngBytes.contentEquals(other.dngBytes)))
    }

    override fun hashCode(): Int {
        var result = jpegBytes.contentHashCode()
        result = 31 * result + (dngBytes?.contentHashCode() ?: 0)
        return result
    }
}
