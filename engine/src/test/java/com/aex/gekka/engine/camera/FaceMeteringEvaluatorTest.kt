package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraMetadata
import com.aex.gekka.domain.model.ProOverrides
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FaceMeteringEvaluatorTest {

    @Test
    fun `evaluateFaceMeteringLocked returns false when tap-AF, AE lock, or manual Pro is active`() {
        val evaluator = FaceMeteringEvaluator()
        val chars = CameraCharacteristicsSnapshot(
            maxAeRegions = 1,
            faceDetectMode = CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE
        )

        assertFalse(
            evaluator.evaluateFaceMeteringLocked(
                rawFaces = emptyArray(),
                nowMs = 1_000L,
                overrides = ProOverrides(),
                characteristics = chars,
                isTapAfActive = true,
                isAeAfLocked = false,
                hasPendingAfRegion = false
            )
        )
        assertFalse(
            evaluator.evaluateFaceMeteringLocked(
                rawFaces = emptyArray(),
                nowMs = 1_500L,
                overrides = ProOverrides(),
                characteristics = chars,
                isTapAfActive = false,
                isAeAfLocked = true,
                hasPendingAfRegion = false
            )
        )
        assertFalse(
            evaluator.evaluateFaceMeteringLocked(
                rawFaces = emptyArray(),
                nowMs = 2_000L,
                overrides = ProOverrides(enabled = true, iso = 200),
                characteristics = chars,
                isTapAfActive = false,
                isAeAfLocked = false,
                hasPendingAfRegion = false
            )
        )
        assertNull(evaluator.activeFaceMeteringRegion)
    }

    @Test
    fun `reset clears cached faces and active face metering region`() {
        val evaluator = FaceMeteringEvaluator()
        evaluator.reset()
        assertNull(evaluator.cachedFaces)
        assertNull(evaluator.activeFaceMeteringRegion)
    }
}
