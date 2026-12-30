package com.aex.gekka.engine.camera

import android.hardware.camera2.CaptureResult
import com.aex.gekka.domain.model.FlashMode

/**
 * Deterministic Camera2 AE precapture state tracker:
 * - Ignores stale pre-trigger frames (`frameNumber < triggerFrameNumber`).
 * - Ignores partial results (`isTotalResult == false`) that omit `CONTROL_AE_STATE` (`null`)
 *   so HAL3 devices with `REQUEST_PARTIAL_RESULT_COUNT > 1` never abort pre-flash metering early.
 * - Counts post-trigger frames at most once per unique `frameNumber` (on total results).
 */
internal class AePrecaptureTracker(
    private val autoSettleFrames: Int = DEFAULT_AUTO_SETTLE_FRAMES,
    private val onFallbackFrames: Int = DEFAULT_ON_FALLBACK_FRAMES
) {
    private var triggerFrameNumber: Long = -1L
    private var lastCountedFrameNumber: Long = -1L
    private var postTriggerFrames: Int = 0
    private var sawPrecaptureState: Boolean = false

    fun reset() {
        triggerFrameNumber = -1L
        lastCountedFrameNumber = -1L
        postTriggerFrames = 0
        sawPrecaptureState = false
    }

    fun onTriggerStarted(frameNumber: Long) {
        if (triggerFrameNumber < 0L) {
            triggerFrameNumber = frameNumber
        }
    }

    fun onResult(
        frameNumber: Long,
        aeState: Int?,
        flashMode: FlashMode,
        isTotalResult: Boolean
    ): Boolean {
        val trigger = triggerFrameNumber
        if (trigger < 0L || frameNumber < trigger) return false

        if (isTotalResult && frameNumber > lastCountedFrameNumber) {
            lastCountedFrameNumber = frameNumber
            postTriggerFrames++
        }

        if (aeState == null) {
            return isTotalResult
        }

        return when (aeState) {
            CaptureResult.CONTROL_AE_STATE_PRECAPTURE,
            CaptureResult.CONTROL_AE_STATE_SEARCHING -> {
                sawPrecaptureState = true
                false
            }
            CaptureResult.CONTROL_AE_STATE_CONVERGED,
            CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED,
            CaptureResult.CONTROL_AE_STATE_LOCKED -> {
                val settledWithoutPrecapture = when (flashMode) {
                    FlashMode.ON -> postTriggerFrames >= onFallbackFrames
                    else -> postTriggerFrames >= autoSettleFrames
                }
                sawPrecaptureState || settledWithoutPrecapture
            }
            else -> sawPrecaptureState
        }
    }

    companion object {
        const val DEFAULT_AUTO_SETTLE_FRAMES = 5
        const val DEFAULT_ON_FALLBACK_FRAMES = 12
    }
}
