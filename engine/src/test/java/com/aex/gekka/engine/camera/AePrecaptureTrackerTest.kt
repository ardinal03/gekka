package com.aex.gekka.engine.camera

import android.hardware.camera2.CaptureResult
import com.aex.gekka.domain.model.FlashMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AePrecaptureTrackerTest {

    @Test
    fun `ignores null AE state on HAL3 partial results and waits for real precapture convergence`() {
        val tracker = AePrecaptureTracker(autoSettleFrames = 5, onFallbackFrames = 12)
        tracker.onTriggerStarted(frameNumber = 10L)

        // Pre-trigger frame must be ignored
        assertFalse(
            tracker.onResult(
                frameNumber = 9L,
                aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                flashMode = FlashMode.ON,
                isTotalResult = true
            )
        )

        // Multiple HAL3 partial results on trigger frame lacking CONTROL_AE_STATE must NOT complete early
        repeat(4) {
            assertFalse(
                tracker.onResult(
                    frameNumber = 10L,
                    aeState = null,
                    flashMode = FlashMode.ON,
                    isTotalResult = false
                )
            )
        }

        // Entering PRECAPTURE state marks precapture active without completing yet
        assertFalse(
            tracker.onResult(
                frameNumber = 10L,
                aeState = CaptureResult.CONTROL_AE_STATE_PRECAPTURE,
                flashMode = FlashMode.ON,
                isTotalResult = true
            )
        )

        // Converged AFTER seeing precapture completes immediately
        assertTrue(
            tracker.onResult(
                frameNumber = 11L,
                aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                flashMode = FlashMode.ON,
                isTotalResult = true
            )
        )
    }

    @Test
    fun `counts post-trigger fallback frames once per unique total frame, not per partial callback`() {
        val tracker = AePrecaptureTracker(autoSettleFrames = 3, onFallbackFrames = 5)
        tracker.onTriggerStarted(frameNumber = 20L)

        // 5 partial callbacks on the same frame 20 + 1 total callback = only 1 frame elapsed
        repeat(5) {
            assertFalse(
                tracker.onResult(
                    frameNumber = 20L,
                    aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                    flashMode = FlashMode.AUTO,
                    isTotalResult = false
                )
            )
        }
        assertFalse(
            tracker.onResult(
                frameNumber = 20L,
                aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                flashMode = FlashMode.AUTO,
                isTotalResult = true
            )
        )
        assertFalse(
            tracker.onResult(
                frameNumber = 21L,
                aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                flashMode = FlashMode.AUTO,
                isTotalResult = true
            )
        )
        // 3rd unique total frame reaches autoSettleFrames=3 and completes
        assertTrue(
            tracker.onResult(
                frameNumber = 22L,
                aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED,
                flashMode = FlashMode.AUTO,
                isTotalResult = true
            )
        )
    }

    @Test
    fun `completes cleanly when a legacy HAL omits AE state on TotalCaptureResult`() {
        val tracker = AePrecaptureTracker()
        tracker.onTriggerStarted(frameNumber = 1L)
        assertTrue(
            tracker.onResult(
                frameNumber = 1L,
                aeState = null,
                flashMode = FlashMode.ON,
                isTotalResult = true
            )
        )
    }
}
