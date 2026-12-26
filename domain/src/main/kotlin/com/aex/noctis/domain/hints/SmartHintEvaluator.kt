package com.aex.noctis.domain.hints

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.NoctisConstants.SmartHint as HintConfig
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.SceneMetrics
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.domain.model.SmartHintAction
import com.aex.noctis.domain.model.SmartHintType
import com.aex.noctis.domain.preset.BuiltInPresets

/**
 * Thread-safe, pure heuristic evaluator for subtle viewfinder Smart Hints.
 * Emits typed [SmartHintType] keys so `:app` resolves localized copy from `strings.xml`.
 */
class SmartHintEvaluator(
    private val dwellMs: Long = HintConfig.DEFAULT_DWELL_MS,
    private val cooldownMs: Long = HintConfig.DEFAULT_COOLDOWN_MS
) {
    private var pendingCandidateId: String? = null
    private var candidateFirstSeenMs: Long = 0L
    private var lastEmittedMs: Long = Long.MIN_VALUE
    private val dismissedHintIds = mutableSetOf<String>()

    @Synchronized
    fun evaluate(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>,
        nowMs: Long
    ): SmartHint? {
        val candidate = detectCandidate(metrics, activePreset, availableLenses)
        if (candidate == null || candidate.id in dismissedHintIds) {
            pendingCandidateId = null
            return null
        }

        if (lastEmittedMs != Long.MIN_VALUE && nowMs >= lastEmittedMs && (nowMs - lastEmittedMs) < cooldownMs) {
            return null
        }

        if (pendingCandidateId != candidate.id || nowMs < candidateFirstSeenMs) {
            pendingCandidateId = candidate.id
            candidateFirstSeenMs = nowMs
            return null
        }

        if ((nowMs - candidateFirstSeenMs) >= dwellMs) {
            lastEmittedMs = nowMs
            pendingCandidateId = null
            return candidate
        }

        return null
    }

    @Synchronized
    fun dismiss(hintId: String, nowMs: Long) {
        dismissedHintIds += hintId
        lastEmittedMs = nowMs
        pendingCandidateId = null
    }

    @Synchronized
    fun resetSession() {
        pendingCandidateId = null
        candidateFirstSeenMs = 0L
        lastEmittedMs = Long.MIN_VALUE
        dismissedHintIds.clear()
    }

    private fun detectCandidate(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>
    ): SmartHint? {
        val isLowLight = metrics.iso >= HintConfig.LOW_LIGHT_ISO ||
            metrics.aeBrightness < HintConfig.LOW_LIGHT_BRIGHTNESS

        if (isLowLight &&
            metrics.currentZoomRatio >= HintConfig.CONCERT_MIN_ZOOM &&
            activePreset.id != BuiltInPresets.CONCERT_STAGE.id
        ) {
            return SmartHint(
                id = "hint_concert_5x",
                type = SmartHintType.CONCERT_5X,
                action = SmartHintAction.ApplyPreset(BuiltInPresets.CONCERT_STAGE.id)
            )
        }

        if (metrics.focusDistanceDiopters >= HintConfig.MACRO_DIOPTERS &&
            metrics.activeLens == LensType.WIDE &&
            LensType.ULTRAWIDE in availableLenses
        ) {
            return SmartHint(
                id = "hint_macro_ultrawide",
                type = SmartHintType.MACRO_ULTRAWIDE,
                action = SmartHintAction.SwitchLens(LensType.ULTRAWIDE)
            )
        }

        if (metrics.faceCount >= 1 &&
            metrics.largestFaceAreaRatio >= HintConfig.PORTRAIT_FACE_AREA &&
            metrics.activeLens == LensType.WIDE &&
            activePreset.category != PresetCategory.PORTRAIT
        ) {
            val has3x = LensType.TELE_3X in availableLenses
            return if (has3x) {
                SmartHint(
                    id = "hint_portrait_3x",
                    type = SmartHintType.PORTRAIT_3X,
                    action = SmartHintAction.SwitchLensAndPreset(
                        lens = LensType.TELE_3X,
                        presetId = BuiltInPresets.SOFT_PORTRAIT.id
                    )
                )
            } else {
                SmartHint(
                    id = "hint_portrait_soft",
                    type = SmartHintType.PORTRAIT_SOFT,
                    action = SmartHintAction.ApplyPreset(BuiltInPresets.SOFT_PORTRAIT.id)
                )
            }
        }

        if (isLowLight && activePreset.category != PresetCategory.NIGHT) {
            return SmartHint(
                id = "hint_low_light_night",
                type = SmartHintType.LOW_LIGHT_NIGHT,
                action = SmartHintAction.ApplyPreset(BuiltInPresets.KYOTO_NIGHT.id)
            )
        }

        return null
    }
}
