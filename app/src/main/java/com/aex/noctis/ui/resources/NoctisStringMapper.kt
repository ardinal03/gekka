package com.aex.noctis.ui.resources

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.DeviceTier
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.SmartHintType
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.domain.preset.BuiltInPresets

/**
 * Centralized UI string resource resolver mapping pure `:domain` types to `res/values/strings.xml`.
 * Eliminates hardcoded Indonesian/English UI copy inside domain and composable files.
 */
object NoctisStringMapper {

    @Composable
    fun deviceTierBadge(identity: DeviceIdentity): String = when (identity.tier) {
        DeviceTier.HERO_S25_ULTRA -> stringResource(R.string.device_badge_hero, identity.marketingName)
        DeviceTier.VERIFIED_GALAXY_FLAGSHIP -> stringResource(
            R.string.device_badge_verified_flagship,
            identity.marketingName
        )
        DeviceTier.STANDARD_ANDROID -> stringResource(R.string.device_badge_standard_fallback)
    }

    @StringRes
    fun captureModeRes(mode: CaptureMode): Int = when (mode) {
        CaptureMode.PHOTO -> R.string.mode_photo
        CaptureMode.VIDEO -> R.string.mode_video
    }

    @StringRes
    fun categoryRes(category: PresetCategory): Int = when (category) {
        PresetCategory.NATURAL -> R.string.category_natural
        PresetCategory.PORTRAIT -> R.string.category_portrait
        PresetCategory.FILM -> R.string.category_film
        PresetCategory.NIGHT -> R.string.category_night
        PresetCategory.TRAVEL_FOOD -> R.string.category_travel_food
        PresetCategory.VIDEO -> R.string.category_video
        PresetCategory.BW -> R.string.category_bw
        PresetCategory.CUSTOM -> R.string.category_custom
    }

    @StringRes
    fun videoQualityRes(option: VideoQualityOption): Int = when (option) {
        VideoQualityOption.UHD_4K_30 -> R.string.video_quality_4k_30
        VideoQualityOption.UHD_4K_60 -> R.string.video_quality_4k_60
        VideoQualityOption.FHD_1080_30 -> R.string.video_quality_1080_30
        VideoQualityOption.FHD_1080_60 -> R.string.video_quality_1080_60
    }

    @StringRes
    fun smartHintRes(type: SmartHintType): Int = when (type) {
        SmartHintType.CONCERT_5X -> R.string.hint_concert_5x
        SmartHintType.MACRO_ULTRAWIDE -> R.string.hint_macro_ultrawide
        SmartHintType.PORTRAIT_3X -> R.string.hint_portrait_3x
        SmartHintType.PORTRAIT_SOFT -> R.string.hint_portrait_soft
        SmartHintType.LOW_LIGHT_NIGHT -> R.string.hint_low_light_night
    }

    @Composable
    fun presetTagline(preset: CameraPreset): String {
        val resId = builtInTaglineRes(preset.id)
        return when {
            resId != null -> stringResource(resId)
            preset.taglineId.isNotBlank() -> preset.taglineId
            else -> stringResource(R.string.tagline_custom_default)
        }
    }

    @StringRes
    private fun builtInTaglineRes(presetId: String): Int? = when (presetId) {
        BuiltInPresets.LEICA_NATURAL.id -> R.string.tagline_leica_natural
        BuiltInPresets.CLEAN_DAYLIGHT.id -> R.string.tagline_clean_daylight
        BuiltInPresets.SOFT_PORTRAIT.id -> R.string.tagline_soft_portrait
        BuiltInPresets.GOLDEN_PORTRAIT.id -> R.string.tagline_golden_skin
        BuiltInPresets.PORTRA_WARM.id -> R.string.tagline_portra_warm
        BuiltInPresets.FUJI_CLASSIC.id -> R.string.tagline_fuji_classic
        BuiltInPresets.KYOTO_NIGHT.id -> R.string.tagline_kyoto_night
        BuiltInPresets.CONCERT_STAGE.id -> R.string.tagline_concert_5x
        BuiltInPresets.MOODY_CAFE.id -> R.string.tagline_cafe_moody
        BuiltInPresets.FOOD_POP.id -> R.string.tagline_food_pop
        BuiltInPresets.CINEMA_TEAL.id -> R.string.tagline_cinema_teal
        BuiltInPresets.NOIR_BW.id -> R.string.tagline_noir_bw
        else -> null
    }
}
