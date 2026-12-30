package com.aex.gekka.domain.model

/**
 * Single centralized registry of domain & cross-module constants to eliminate scattered magic values.
 */
object GekkaConstants {

    object Brand {
        const val APP_NAME = "Gekka"
        const val FRAME_BRAND_MARK = "GEKKA"
        const val FRAME_SEPARATOR = "  •  "
    }

    object Storage {
        const val ALBUM_SUBFOLDER = "Gekka"
        const val ORIGINALS_SUBFOLDER = "Originals"
        const val PRESET_STORE_DIR = "gekka_store"
        const val PRESET_CATALOG_FILE = "gekka_presets.json"
        const val PRESET_CATALOG_TEMP_FILE = "gekka_presets.json.tmp"
        const val SETTINGS_DATASTORE_NAME = "gekka_settings"
        const val SETTINGS_DATASTORE_FILE = "gekka_settings.preferences_pb"
        const val LUTS_SUBDIR = "luts"
        const val PHOTO_PREFIX = "GEKKA"
        const val ORIGINAL_SUFFIX = "orig"
        const val VIDEO_PREFIX = "GEKKA_VID"
        const val JPEG_EXT = "jpg"
        const val MP4_EXT = "mp4"
        const val MIME_JPEG = "image/jpeg"
        const val MIME_MP4 = "video/mp4"
        const val DEFAULT_SLUG = "look"
        const val FILE_TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss"
        const val DEFAULT_JPEG_QUALITY = 95
        const val MIN_JPEG_QUALITY = 70
        const val MAX_JPEG_QUALITY = 100
        const val DEFAULT_GALLERY_LIMIT = 60
        const val DEFAULT_DECODE_MAX_EDGE_PX = 4096
        const val PRESET_THUMB_EDGE_PX = 144
        const val CUSTOM_PRESET_ID_PREFIX = "custom_"
        const val LUT_FILE_PREFIX = "lut_"
        const val LUT_FILE_EXT = ".cube"
        const val BUNDLED_LUT_PREFIX = "asset://luts/"
        const val DEFAULT_CUSTOM_PRESET_NAME = "Preset Saya"
        const val DEFAULT_CUSTOM_LUT_NAME = "Custom LUT"
        const val MAX_BATCH_PHOTOS = 20
        const val MAX_COLLAGE_SHARE_PHOTOS = 3

        fun bundledLutPath(presetId: String): String = "$BUNDLED_LUT_PREFIX$presetId$LUT_FILE_EXT"

        fun isBundledLutPath(path: String?): Boolean =
            path != null && path.startsWith(BUNDLED_LUT_PREFIX)
    }

    object Device {
        const val SAMSUNG_MANUFACTURER = "samsung"
        const val FALLBACK_DEVICE_NAME = "Android Device"
    }

    object Slider {
        const val EXPOSURE_SCALE = 0.55f
        const val SHADOW_RECOVERY_SCALE = 0.15f
        const val WARMTH_SCALE = 0.45f
        const val CLARITY_SCALE = 0.60f

        const val EXPOSURE_MIN = -1.5f
        const val EXPOSURE_MAX = 1.5f
        const val CONTRAST_MIN = 0.65f
        const val CONTRAST_MAX = 1.50f
        const val UNIT_SIGNED_MIN = -1.0f
        const val UNIT_SIGNED_MAX = 1.0f
        const val SATURATION_MIN = 0.0f
        const val SATURATION_MAX = 1.60f
        const val VIBRANCE_MIN = -0.6f
        const val VIBRANCE_MAX = 0.6f
        const val GRAIN_MAX = 0.40f
        const val HALATION_MAX = 0.45f
        const val VIGNETTE_MAX = 0.60f
        const val FADE_BLACK_MAX = 0.20f
        const val HIGHLIGHT_ROLLOFF_MAX = 1.0f
        const val SKIN_PROTECTION_MAX = 1.0f
        const val CHROMATIC_ABERRATION_MAX = 0.004f
    }

    object Lut {
        const val MIN_3D_SIZE = 2
        const val MAX_3D_SIZE = 65
        const val CHANNELS_RGB = 3
        const val MAX_FILE_BYTES = 12L * 1024L * 1024L
    }

    object OpticalFx {
        const val GRAIN_SOFT = 0.075f
        const val GRAIN_COARSE = 0.18f
        const val DEFAULT_GLOW_HALATION = 0.22f
        const val DATE_STAMP_COLOR_ARGB = 0xFFFF6E24.toInt()
        const val DATE_STAMP_CORE_ARGB = 0xFFFFB057.toInt()
        const val DATE_STAMP_GLOW_ARGB = 0xCCFF3D00.toInt()
        const val DATE_STAMP_OUTER_GLOW_ARGB = 0x77FF2A00.toInt()
        const val DATE_STAMP_TEXT_SIZE_RATIO = 0.036f
        const val DATE_STAMP_MIN_TEXT_SIZE_PX = 18f
        const val DATE_STAMP_MARGIN_RATIO = 0.048f
        const val DATE_STAMP_MIN_MARGIN_PX = 18f
    }

    object SmartHint {
        const val DEFAULT_DWELL_MS = 1_500L
        const val DEFAULT_COOLDOWN_MS = 8_000L
        const val LOW_LIGHT_ISO = 1600
        const val LOW_LIGHT_BRIGHTNESS = 0.22f
        const val NIGHT_BOOST_ISO = 2400
        const val NIGHT_BOOST_BRIGHTNESS = 0.17f
        const val VERY_LOW_LIGHT_ISO = 3200
        const val VERY_LOW_LIGHT_BRIGHTNESS = 0.14f
        const val SELFIE_FLASH_AUTO_ISO = 1400
        const val SELFIE_FLASH_AUTO_BRIGHTNESS = 0.28f
        const val MACRO_DIOPTERS = 7.0f
        const val PORTRAIT_FACE_AREA = 0.08f
        const val CONCERT_MIN_ZOOM = 4.5f
    }

    object SignatureFrame {
        const val SIDE_PADDING_RATIO = 0.025f
        const val MIN_SIDE_PADDING_PX = 12
        const val BOTTOM_BAR_RATIO = 0.105f
        const val MIN_BOTTOM_BAR_PX = 72
        const val POLAROID_SIDE_RATIO = 0.055f
        const val POLAROID_TOP_RATIO = 0.055f
        const val POLAROID_BOTTOM_RATIO = 0.21f
        const val MIN_POLAROID_BOTTOM_PX = 112
        const val FILM_SIDE_RATIO = 0.025f
        const val FILM_RAIL_RATIO = 0.105f
        const val MIN_FILM_RAIL_PX = 68
        const val FILM_EDGE_STOCK = "GEKKA 400"
        const val FILM_FRAME_INDEX = "36A"
        const val BAR_TEXT_BASELINE_RATIO = 0.56f
        const val TEXT_SIZE_RATIO = 0.24f
        const val MIN_TEXT_SIZE_PX = 20f
        const val RIGHT_TEXT_SCALE = 0.90f
        const val INNER_MARGIN_RATIO = 0.10f
        const val MIN_INNER_MARGIN_PX = 8f
        const val DOT_RADIUS_RATIO = 0.22f
        const val DOT_OFFSET_Y_RATIO = 0.30f
        const val DOT_GAP_MULTIPLIER = 2.4f
        const val LEFT_LETTER_SPACING = 0.08f
        const val RIGHT_LETTER_SPACING = 0.10f
        const val MIN_TEXT_GAP_PX = 24f
        const val MIN_SCALED_TEXT_SIZE_PX = 12f
    }

    object ShaderUniforms {
        const val TEX_MATRIX = "uTexMatrix"
        const val INPUT_TEX = "uInputTex"
        const val LUT_TEX = "uLutTex"
        const val HAS_LUT = "uHasLut"
        const val LUT_SIZE = "uLutSize"
        const val LUT_DOMAIN_MIN = "uLutDomainMin"
        const val LUT_DOMAIN_MAX = "uLutDomainMax"
        const val INTENSITY = "uIntensity"
        const val EXPOSURE = "uExposure"
        const val CONTRAST = "uContrast"
        const val HIGHLIGHTS = "uHighlights"
        const val SHADOWS = "uShadows"
        const val WARMTH = "uWarmth"
        const val TINT = "uTint"
        const val SATURATION = "uSaturation"
        const val VIBRANCE = "uVibrance"
        const val CLARITY = "uClarity"
        const val GRAIN = "uGrain"
        const val HALATION = "uHalation"
        const val VIGNETTE = "uVignette"
        const val FADE_BLACK = "uFadeBlack"
        const val TIME_SEC = "uTimeSec"
        const val TEXEL_SIZE = "uTexelSize"
        const val VIEWPORT_ASPECT = "uViewportAspect"
        const val BLUR_AMOUNT = "uBlurAmount"
        const val HALATION_TEX = "uHalationTex"
        const val HAS_HALATION_TEX = "uHasHalationTex"
        const val HALATION_TINT = "uHalationTint"
        const val GRAIN_CHROMA = "uGrainChroma"
        const val BLUR_DIRECTION = "uBlurDirection"
        const val HIGHLIGHT_ROLLOFF = "uHighlightRollOff"
        const val SKIN_PROTECTION = "uSkinProtection"
        const val CHROMATIC_ABERRATION = "uChromaticAberration"
    }
}
