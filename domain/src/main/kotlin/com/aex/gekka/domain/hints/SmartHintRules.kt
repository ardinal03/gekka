package com.aex.gekka.domain.hints

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GekkaConstants.SmartHint as HintConfig
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SceneMetrics
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.model.SmartHintType
import com.aex.gekka.domain.preset.BuiltInPresets

/**
 * Stateless scene-heuristic detector for Gekka Smart Hints.
 */
internal object SmartHintRules {

    fun detectCandidate(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>,
        supportedExtensions: Set<ExtensionMode>,
        activeSceneBoost: PhotoSceneBoost,
        isDismissed: (String, SmartHintAction) -> Boolean
    ): SmartHint? {
        val isLowLight = metrics.iso >= HintConfig.LOW_LIGHT_ISO ||
            metrics.aeBrightness < HintConfig.LOW_LIGHT_BRIGHTNESS

        val isNightPreset = activePreset.id == BuiltInPresets.CINE_800T.id ||
            activePreset.id == BuiltInPresets.NEON_NIGHT.id ||
            activePreset.id == BuiltInPresets.PARTY_FLASH.id
        val isPortraitPreset = activePreset.id == BuiltInPresets.DSLR_CLASSIC.id ||
            activePreset.id == BuiltInPresets.GOLD_200.id

        if (isLowLight &&
            metrics.currentZoomRatio >= HintConfig.CONCERT_MIN_ZOOM &&
            !isNightPreset
        ) {
            val action = SmartHintAction.ApplyPreset(BuiltInPresets.CINE_800T.id)
            if (!isDismissed("hint_concert_5x", action)) {
                return SmartHint("hint_concert_5x", SmartHintType.CONCERT_5X, action)
            }
        }

        if (metrics.focusDistanceDiopters >= HintConfig.MACRO_DIOPTERS &&
            metrics.activeLens == LensType.WIDE &&
            LensType.ULTRAWIDE in availableLenses
        ) {
            val action = SmartHintAction.SwitchLens(LensType.ULTRAWIDE)
            if (!isDismissed("hint_macro_ultrawide", action)) {
                return SmartHint("hint_macro_ultrawide", SmartHintType.MACRO_ULTRAWIDE, action)
            }
        }

        if (metrics.faceCount >= 1 &&
            metrics.largestFaceAreaRatio >= HintConfig.PORTRAIT_FACE_AREA &&
            metrics.activeLens == LensType.WIDE &&
            !isPortraitPreset
        ) {
            val portraitCandidate = if (LensType.TELE_3X in availableLenses) {
                SmartHint(
                    id = "hint_portrait_3x",
                    type = SmartHintType.PORTRAIT_3X,
                    action = SmartHintAction.SwitchLensAndPreset(
                        lens = LensType.TELE_3X,
                        presetId = BuiltInPresets.DSLR_CLASSIC.id
                    )
                )
            } else {
                SmartHint(
                    id = "hint_portrait_soft",
                    type = SmartHintType.PORTRAIT_SOFT,
                    action = SmartHintAction.ApplyPreset(BuiltInPresets.GOLD_200.id)
                )
            }
            if (!isDismissed(portraitCandidate.id, portraitCandidate.action)) {
                return portraitCandidate
            }
        }

        if (metrics.faceCount >= 1 &&
            metrics.largestFaceAreaRatio >= HintConfig.PORTRAIT_FACE_AREA &&
            ExtensionMode.BOKEH in supportedExtensions &&
            activeSceneBoost != PhotoSceneBoost.PORTRAIT
        ) {
            val action = SmartHintAction.EnableSceneBoost(PhotoSceneBoost.PORTRAIT)
            if (!isDismissed("hint_boost_portrait_blur", action)) {
                return SmartHint("hint_boost_portrait_blur", SmartHintType.BOOST_PORTRAIT_BLUR, action)
            }
        }

        if (isLowLight && !isNightPreset) {
            val action = SmartHintAction.ApplyPreset(BuiltInPresets.CINE_800T.id)
            if (!isDismissed("hint_low_light_night", action)) {
                return SmartHint("hint_low_light_night", SmartHintType.LOW_LIGHT_NIGHT, action)
            }
        }

        val isNightBoostDark = metrics.iso >= HintConfig.NIGHT_BOOST_ISO ||
            metrics.aeBrightness < HintConfig.NIGHT_BOOST_BRIGHTNESS
        if (isNightBoostDark &&
            ExtensionMode.NIGHT in supportedExtensions &&
            activeSceneBoost != PhotoSceneBoost.NIGHT
        ) {
            val action = SmartHintAction.EnableSceneBoost(PhotoSceneBoost.NIGHT)
            if (!isDismissed("hint_boost_night_mode", action)) {
                return SmartHint("hint_boost_night_mode", SmartHintType.BOOST_NIGHT_MODE, action)
            }
        }

        val isVeryLowLight = metrics.iso >= HintConfig.VERY_LOW_LIGHT_ISO ||
            metrics.aeBrightness < HintConfig.VERY_LOW_LIGHT_BRIGHTNESS
        val isSlowShutterNightPreset = activePreset.id == BuiltInPresets.CINE_800T.id ||
            activePreset.id == BuiltInPresets.NEON_NIGHT.id
        if (isVeryLowLight && isSlowShutterNightPreset) {
            val action = SmartHintAction.Acknowledge
            if (!isDismissed("hint_hold_steady_low_light", action)) {
                return SmartHint("hint_hold_steady_low_light", SmartHintType.HOLD_STEADY_LOW_LIGHT, action)
            }
        }

        return null
    }
}
