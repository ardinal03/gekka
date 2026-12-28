package com.aex.noctis.ui.resources

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.DeviceTier
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.PresetTab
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
    fun lensFriendlyRes(lens: LensType): Int = when (lens) {
        LensType.ULTRAWIDE -> R.string.lens_label_ultrawide
        LensType.WIDE -> R.string.lens_label_wide
        LensType.STREET_1_5X -> R.string.lens_label_street
        LensType.TELE_3X -> R.string.lens_label_portrait
        LensType.PERISCOPE_5X -> R.string.lens_label_zoom
        LensType.ZOOM_10X -> R.string.lens_label_super_zoom
        LensType.FRONT -> R.string.lens_label_front
    }

    @StringRes
    fun smartHintRes(type: SmartHintType): Int = when (type) {
        SmartHintType.ENABLE_FLASH_PARTY -> R.string.hint_party_flash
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
