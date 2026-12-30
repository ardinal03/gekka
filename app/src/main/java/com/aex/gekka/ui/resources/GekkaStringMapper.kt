package com.aex.gekka.ui.resources

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.DeviceTier
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SmartHintType
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.preset.BuiltInPresets

/**
 * Centralized UI string resource resolver mapping pure `:domain` types to `res/values/strings.xml`.
 * Eliminates hardcoded Indonesian/English UI copy inside domain and composable files.
 */
object GekkaStringMapper {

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
        PresetCategory.ANALOG -> R.string.category_analog
        PresetCategory.CCD_2000S -> R.string.category_ccd_2000s
        PresetCategory.MODERN -> R.string.category_modern
        PresetCategory.CUSTOM -> R.string.category_custom
    }

    @StringRes
    fun presetTabRes(tab: PresetTab): Int = when (tab) {
        PresetTab.DAILY_PICKS -> R.string.tab_daily_picks
        PresetTab.ANALOG -> R.string.category_analog
        PresetTab.CCD_2000S -> R.string.category_ccd_2000s
        PresetTab.MODERN -> R.string.category_modern
        PresetTab.CUSTOM -> R.string.category_custom
    }

    @StringRes
    fun grainLevelRes(level: GrainLevel): Int = when (level) {
        GrainLevel.OFF -> R.string.fx_grain_off
        GrainLevel.SOFT -> R.string.fx_grain_soft
        GrainLevel.COARSE -> R.string.fx_grain_coarse
    }

    @StringRes
    fun videoQualityRes(option: VideoQualityOption): Int = when (option) {
        VideoQualityOption.UHD_4K_30 -> R.string.video_quality_4k_30
        VideoQualityOption.UHD_4K_60 -> R.string.video_quality_4k_60
        VideoQualityOption.FHD_1080_30 -> R.string.video_quality_1080_30
        VideoQualityOption.FHD_1080_60 -> R.string.video_quality_1080_60
    }

    @StringRes
    fun photoAspectRatioRes(ratio: PhotoAspectRatio): Int = when (ratio) {
        PhotoAspectRatio.RATIO_3_4 -> R.string.ratio_3_4
        PhotoAspectRatio.RATIO_2_3 -> R.string.ratio_2_3
        PhotoAspectRatio.RATIO_1_1 -> R.string.ratio_1_1
        PhotoAspectRatio.RATIO_9_16 -> R.string.ratio_9_16
        PhotoAspectRatio.FULL -> R.string.ratio_full
    }

    @StringRes
    fun photoAspectRatioSubtitleRes(ratio: PhotoAspectRatio): Int = when (ratio) {
        PhotoAspectRatio.RATIO_3_4 -> R.string.ratio_sub_3_4
        PhotoAspectRatio.RATIO_2_3 -> R.string.ratio_sub_2_3
        PhotoAspectRatio.RATIO_1_1 -> R.string.ratio_sub_1_1
        PhotoAspectRatio.RATIO_9_16 -> R.string.ratio_sub_9_16
        PhotoAspectRatio.FULL -> R.string.ratio_sub_full
    }

    @StringRes
    fun zoomRoleRes(zoomRatio: Float): Int = when {
        zoomRatio < 0.85f -> R.string.lens_role_wide
        zoomRatio < 1.35f -> R.string.lens_role_normal
        zoomRatio < 2.4f -> R.string.lens_role_street
        zoomRatio < 4.3f -> R.string.lens_role_portrait
        zoomRatio < 8.5f -> R.string.lens_role_zoom
        else -> R.string.lens_role_super_zoom
    }

    @StringRes
    fun presetSituationRes(preset: CameraPreset): Int = when (preset.id) {
        CameraPreset.ORIGINAL_ID -> R.string.sit_original
        BuiltInPresets.GOLD_200.id -> R.string.sit_gold_200
        BuiltInPresets.SUPERIA_400.id -> R.string.sit_superia_400
        BuiltInPresets.CINE_800T.id -> R.string.sit_cine_800t
        BuiltInPresets.KODA_64.id -> R.string.sit_koda_64
        BuiltInPresets.VELVIA_50.id -> R.string.sit_velvia_50
        BuiltInPresets.HP5_400_BW.id -> R.string.sit_hp5_400_bw
        BuiltInPresets.TRIX_400_BW.id -> R.string.sit_trix_400_bw
        BuiltInPresets.CYBER_2004.id -> R.string.sit_cyber_2004
        BuiltInPresets.FINEPIX_CHROME.id -> R.string.sit_finepix_chrome
        BuiltInPresets.DV_CAM_2001.id -> R.string.sit_dv_cam_2001
        BuiltInPresets.DSLR_CLASSIC.id -> R.string.sit_dslr_classic
        BuiltInPresets.PARTY_FLASH.id -> R.string.sit_party_flash
        BuiltInPresets.CINEMA_2383.id -> R.string.sit_cinema_2383
        BuiltInPresets.DOCU_NEUTRAL.id -> R.string.sit_docu_neutral
        BuiltInPresets.EDITORIAL_MATTE.id -> R.string.sit_editorial_matte
        BuiltInPresets.NEON_NIGHT.id -> R.string.sit_neon_night
        BuiltInPresets.LEICA_MONO_BW.id -> R.string.sit_leica_mono_bw
        else -> R.string.sit_custom
    }

    @StringRes
    fun photoSceneBoostRes(boost: PhotoSceneBoost): Int = when (boost) {
        PhotoSceneBoost.STANDARD -> R.string.scene_boost_standard
        PhotoSceneBoost.NIGHT -> R.string.scene_boost_night
        PhotoSceneBoost.PORTRAIT -> R.string.scene_boost_portrait
    }

    @StringRes
    fun smartHintRes(type: SmartHintType): Int = when (type) {
        SmartHintType.ENABLE_FLASH_PARTY -> R.string.hint_party_flash
        SmartHintType.CONCERT_5X -> R.string.hint_concert_5x
        SmartHintType.MACRO_ULTRAWIDE -> R.string.hint_macro_ultrawide
        SmartHintType.PORTRAIT_3X -> R.string.hint_portrait_3x
        SmartHintType.PORTRAIT_SOFT -> R.string.hint_portrait_soft
        SmartHintType.LOW_LIGHT_NIGHT -> R.string.hint_low_light_night
        SmartHintType.BOOST_NIGHT_MODE -> R.string.hint_boost_night_mode
        SmartHintType.BOOST_PORTRAIT_BLUR -> R.string.hint_boost_portrait_blur
        SmartHintType.HOLD_STEADY_LOW_LIGHT -> R.string.hint_hold_steady_low_light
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

    fun splitTagline(raw: String): Pair<String, String> {
        val parts = raw.split(';', limit = 2)
        val title = parts[0].trim()
        val desc = parts.getOrNull(1)?.trim()
            ?.replaceFirstChar { ch -> ch.uppercaseChar() }
            .orEmpty()
        return title to desc
    }

    @StringRes
    private fun builtInTaglineRes(presetId: String): Int? = when (presetId) {
        CameraPreset.ORIGINAL_ID -> R.string.tagline_original
        BuiltInPresets.GOLD_200.id -> R.string.tagline_gold_200
        BuiltInPresets.SUPERIA_400.id -> R.string.tagline_superia_400
        BuiltInPresets.CINE_800T.id -> R.string.tagline_cine_800t
        BuiltInPresets.KODA_64.id -> R.string.tagline_koda_64
        BuiltInPresets.VELVIA_50.id -> R.string.tagline_velvia_50
        BuiltInPresets.HP5_400_BW.id -> R.string.tagline_hp5_400_bw
        BuiltInPresets.TRIX_400_BW.id -> R.string.tagline_trix_400_bw
        BuiltInPresets.CYBER_2004.id -> R.string.tagline_cyber_2004
        BuiltInPresets.FINEPIX_CHROME.id -> R.string.tagline_finepix_chrome
        BuiltInPresets.DV_CAM_2001.id -> R.string.tagline_dv_cam_2001
        BuiltInPresets.DSLR_CLASSIC.id -> R.string.tagline_dslr_classic
        BuiltInPresets.PARTY_FLASH.id -> R.string.tagline_party_flash
        BuiltInPresets.CINEMA_2383.id -> R.string.tagline_cinema_2383
        BuiltInPresets.DOCU_NEUTRAL.id -> R.string.tagline_docu_neutral
        BuiltInPresets.EDITORIAL_MATTE.id -> R.string.tagline_editorial_matte
        BuiltInPresets.NEON_NIGHT.id -> R.string.tagline_neon_night
        BuiltInPresets.LEICA_MONO_BW.id -> R.string.tagline_leica_mono_bw
        else -> null
    }
}
