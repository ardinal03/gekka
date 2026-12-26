package com.aex.noctis.domain.hints

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.SceneMetrics
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.domain.model.SmartHintAction
import com.aex.noctis.domain.preset.BuiltInPresets

/**
 * Pure, stateful-with-injectable-clock heuristic evaluator for subtle viewfinder Smart Hints.
 * Applies dwell debounce (>= 1.5s) and cooldown (>= 8s) so hints never flicker or spam.
 */
class SmartHintEvaluator(
    private val dwellMs: Long = 1_500L,
    private val cooldownMs: Long = 8_000L
) {
    private var pendingCandidateId: String? = null
    private var candidateFirstSeenMs: Long = 0L
    private var lastEmittedMs: Long = Long.MIN_VALUE
    private val dismissedHintIds = mutableSetOf<String>()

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

        if (lastEmittedMs != Long.MIN_VALUE && (nowMs - lastEmittedMs) < cooldownMs) {
            return null
        }

        if (pendingCandidateId != candidate.id) {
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

    fun dismiss(hintId: String, nowMs: Long) {
        dismissedHintIds += hintId
        lastEmittedMs = nowMs
        pendingCandidateId = null
    }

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
        val isLowLight = metrics.iso >= LOW_LIGHT_ISO || metrics.aeBrightness < LOW_LIGHT_BRIGHTNESS

        // 1. Concert / Far Zoom in Low Light (highest specificity)
        if (isLowLight && metrics.currentZoomRatio >= 4.5f && activePreset.id != BuiltInPresets.CONCERT_STAGE.id) {
            return SmartHint(
                id = "hint_concert_5x",
                messageId = "Zoom jauh di gelap — coba Concert Stage",
                action = SmartHintAction.ApplyPreset(BuiltInPresets.CONCERT_STAGE.id)
            )
        }

        // 2. Close Macro Subject on 1x -> suggest 0.6x Ultrawide Macro AF (only if device has 0.6x)
        if (metrics.focusDistanceDiopters >= MACRO_DIOPTERS &&
            metrics.activeLens == LensType.WIDE &&
            LensType.ULTRAWIDE in availableLenses
        ) {
            return SmartHint(
                id = "hint_macro_ultrawide",
                messageId = "Objek dekat — pindah ke 0.6x Macro",
                action = SmartHintAction.SwitchLens(LensType.ULTRAWIDE)
            )
        }

        // 3. Portrait Face Detection on 1x -> suggest Soft Portrait (+ 3x if device has 3x lens)
        if (metrics.faceCount >= 1 &&
            metrics.largestFaceAreaRatio >= PORTRAIT_FACE_AREA &&
            metrics.activeLens == LensType.WIDE &&
            activePreset.category != PresetCategory.PORTRAIT
        ) {
            val has3x = LensType.TELE_3X in availableLenses
            return if (has3x) {
                SmartHint(
                    id = "hint_portrait_3x",
                    messageId = "Foto orang? Coba Soft Portrait 3x",
                    action = SmartHintAction.SwitchLensAndPreset(
                        lens = LensType.TELE_3X,
                        presetId = BuiltInPresets.SOFT_PORTRAIT.id
                    )
                )
            } else {
                SmartHint(
                    id = "hint_portrait_soft",
                    messageId = "Foto orang? Coba Soft Portrait",
                    action = SmartHintAction.ApplyPreset(BuiltInPresets.SOFT_PORTRAIT.id)
                )
            }
        }

        // 4. General Low Light -> suggest Kyoto Night
        if (isLowLight && activePreset.category != PresetCategory.NIGHT) {
            return SmartHint(
                id = "hint_low_light_night",
                messageId = "Cahaya redup — coba Kyoto Night",
                action = SmartHintAction.ApplyPreset(BuiltInPresets.KYOTO_NIGHT.id)
            )
        }

        return null
    }

    companion object {
        private const val LOW_LIGHT_ISO = 1600
        private const val LOW_LIGHT_BRIGHTNESS = 0.22f
        private const val MACRO_DIOPTERS = 7.0f
        private const val PORTRAIT_FACE_AREA = 0.08f
    }
}
