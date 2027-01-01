package com.aex.gekka.domain.hints

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.GekkaConstants.SmartHint as HintConfig
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SceneMetrics
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.model.SmartHintType
import com.aex.gekka.domain.preset.BuiltInPresets
import javax.inject.Inject

/**
 * Thread-safe, pure heuristic evaluator for subtle viewfinder Smart Hints.
 * Emits typed [SmartHintType] keys so `:app` resolves localized copy from `strings.xml`.
 */
class SmartHintEvaluator(
    dwellMs: Long = HintConfig.DEFAULT_DWELL_MS,
    cooldownMs: Long = HintConfig.DEFAULT_COOLDOWN_MS
) {
    @Inject
    constructor() : this(
        dwellMs = HintConfig.DEFAULT_DWELL_MS,
        cooldownMs = HintConfig.DEFAULT_COOLDOWN_MS
    )
    private val safeDwellMs = dwellMs.coerceAtLeast(0L)
    private val safeCooldownMs = cooldownMs.coerceAtLeast(0L)
    private var pendingCandidateId: String? = null
    private var candidateFirstSeenMs: Long = 0L
    private var lastEmittedMs: Long? = null
    private val dismissedHintIds = mutableSetOf<String>()
    private val dismissedActions = mutableSetOf<SmartHintAction>()
    private val emittedActionsById = mutableMapOf<String, SmartHintAction>()

    @Synchronized
    fun evaluate(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>,
        nowMs: Long,
        supportedExtensions: Set<ExtensionMode> = emptySet(),
        activeSceneBoost: PhotoSceneBoost = PhotoSceneBoost.STANDARD
    ): SmartHint? {
        val candidate = detectCandidate(
            metrics = metrics,
            activePreset = activePreset,
            availableLenses = availableLenses,
            supportedExtensions = supportedExtensions,
            activeSceneBoost = activeSceneBoost
        )
        if (candidate == null) {
            pendingCandidateId = null
            return null
        }

        val lastEmitted = lastEmittedMs
        if (lastEmitted != null) {
            if (nowMs < lastEmitted) {
                // Backward clock jump: reset anchor instead of bypassing cooldown
                lastEmittedMs = nowMs
                return null
            }
            if ((nowMs - lastEmitted) < safeCooldownMs) {
                return null
            }
        }

        if (pendingCandidateId != candidate.id || nowMs < candidateFirstSeenMs) {
            pendingCandidateId = candidate.id
            candidateFirstSeenMs = nowMs
            return null
        }

        if ((nowMs - candidateFirstSeenMs) >= safeDwellMs) {
            lastEmittedMs = nowMs
            pendingCandidateId = null
            emittedActionsById[candidate.id] = candidate.action
            return candidate
        }

        return null
    }

    @Synchronized
    fun partyFlashPrompt(activePreset: CameraPreset, flashMode: FlashMode): SmartHint? {
        if (activePreset.id != BuiltInPresets.PARTY_FLASH.id || flashMode != FlashMode.OFF) {
            return null
        }
        val hintId = "hint_party_flash"
        if (isDismissed(hintId, SmartHintAction.EnableFlash)) return null
        emittedActionsById[hintId] = SmartHintAction.EnableFlash
        return SmartHint(
            id = hintId,
            type = SmartHintType.ENABLE_FLASH_PARTY,
            action = SmartHintAction.EnableFlash
        )
    }

    @Synchronized
    fun dismiss(hintId: String, nowMs: Long) {
        dismissedHintIds += hintId
        emittedActionsById[hintId]?.let { dismissedActions += it }
        lastEmittedMs = nowMs
        pendingCandidateId = null
    }

    @Synchronized
    fun resetSession() {
        pendingCandidateId = null
        candidateFirstSeenMs = 0L
        lastEmittedMs = null
        dismissedHintIds.clear()
        dismissedActions.clear()
        emittedActionsById.clear()
    }

    private fun isDismissed(hintId: String, action: SmartHintAction): Boolean =
        hintId in dismissedHintIds || action in dismissedActions

    private fun detectCandidate(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>,
        supportedExtensions: Set<ExtensionMode>,
        activeSceneBoost: PhotoSceneBoost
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
                return SmartHint(
                    id = "hint_concert_5x",
                    type = SmartHintType.CONCERT_5X,
                    action = action
                )
            }
        }

        if (metrics.focusDistanceDiopters >= HintConfig.MACRO_DIOPTERS &&
            metrics.activeLens == LensType.WIDE &&
            LensType.ULTRAWIDE in availableLenses
        ) {
            val action = SmartHintAction.SwitchLens(LensType.ULTRAWIDE)
            if (!isDismissed("hint_macro_ultrawide", action)) {
                return SmartHint(
                    id = "hint_macro_ultrawide",
                    type = SmartHintType.MACRO_ULTRAWIDE,
                    action = action
                )
            }
        }

        if (metrics.faceCount >= 1 &&
            metrics.largestFaceAreaRatio >= HintConfig.PORTRAIT_FACE_AREA &&
            metrics.activeLens == LensType.WIDE &&
            !isPortraitPreset
        ) {
            val has3x = LensType.TELE_3X in availableLenses
            val portraitCandidate = if (has3x) {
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
                return SmartHint(
                    id = "hint_boost_portrait_blur",
                    type = SmartHintType.BOOST_PORTRAIT_BLUR,
                    action = action
                )
            }
        }

        if (isLowLight && !isNightPreset) {
            val action = SmartHintAction.ApplyPreset(BuiltInPresets.CINE_800T.id)
            if (!isDismissed("hint_low_light_night", action)) {
                return SmartHint(
                    id = "hint_low_light_night",
                    type = SmartHintType.LOW_LIGHT_NIGHT,
                    action = action
                )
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
                return SmartHint(
                    id = "hint_boost_night_mode",
                    type = SmartHintType.BOOST_NIGHT_MODE,
                    action = action
                )
            }
        }

        val isVeryLowLight = metrics.iso >= HintConfig.VERY_LOW_LIGHT_ISO ||
            metrics.aeBrightness < HintConfig.VERY_LOW_LIGHT_BRIGHTNESS
        val isSlowShutterNightPreset = activePreset.id == BuiltInPresets.CINE_800T.id ||
            activePreset.id == BuiltInPresets.NEON_NIGHT.id
        if (isVeryLowLight && isSlowShutterNightPreset) {
            val action = SmartHintAction.Acknowledge
            if (!isDismissed("hint_hold_steady_low_light", action)) {
                return SmartHint(
                    id = "hint_hold_steady_low_light",
                    type = SmartHintType.HOLD_STEADY_LOW_LIGHT,
                    action = action
                )
            }
        }

        return null
    }
}
