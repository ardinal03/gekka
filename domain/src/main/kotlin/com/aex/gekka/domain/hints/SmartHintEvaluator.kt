package com.aex.gekka.domain.hints

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GekkaConstants.SmartHint as HintConfig
import com.aex.gekka.domain.model.LensType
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
        val candidate = SmartHintRules.detectCandidate(
            metrics = metrics,
            activePreset = activePreset,
            availableLenses = availableLenses,
            supportedExtensions = supportedExtensions,
            activeSceneBoost = activeSceneBoost,
            isDismissed = ::isDismissed
        )
        if (candidate == null) {
            pendingCandidateId = null
            return null
        }

        val lastEmitted = lastEmittedMs
        if (lastEmitted != null) {
            if (nowMs < lastEmitted) {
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
            if (safeDwellMs > 0L) return null
        }

        if ((nowMs - candidateFirstSeenMs) >= safeDwellMs) {
            lastEmittedMs = nowMs
            pendingCandidateId = null
            recordEmittedAction(candidate.id, candidate.action)
            return candidate
        }

        return null
    }

    /**
     * Evaluates the immediate Party Flash reminder when `PARTY_FLASH` is active with flash OFF.
     * Intentionally bypasses [safeCooldownMs] so explicit preset selection prompts immediately.
     */
    @Synchronized
    fun partyFlashPrompt(activePreset: CameraPreset, flashMode: FlashMode): SmartHint? {
        if (activePreset.id != BuiltInPresets.PARTY_FLASH.id || flashMode != FlashMode.OFF) {
            return null
        }
        val hintId = "hint_party_flash"
        if (isDismissed(hintId, SmartHintAction.EnableFlash)) return null
        recordEmittedAction(hintId, SmartHintAction.EnableFlash)
        return SmartHint(
            id = hintId,
            type = SmartHintType.ENABLE_FLASH_PARTY,
            action = SmartHintAction.EnableFlash
        )
    }

    @Synchronized
    fun dismiss(hintId: String, nowMs: Long) {
        if (dismissedHintIds.size < MAX_TRACKED_HINTS) {
            dismissedHintIds += hintId
        }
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

    private fun recordEmittedAction(hintId: String, action: SmartHintAction) {
        if (emittedActionsById.size < MAX_TRACKED_HINTS) {
            emittedActionsById[hintId] = action
        }
    }

    private fun isDismissed(hintId: String, action: SmartHintAction): Boolean =
        hintId in dismissedHintIds || action in dismissedActions

    companion object {
        private const val MAX_TRACKED_HINTS = 64
    }
}
