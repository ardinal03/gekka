package com.aex.gekka.domain.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceMeteringTrackerTest {

    private val sensor = SensorRegion(0, 0, 4000, 3000)

    @Test
    fun `ignores tiny and full-frame faces and obeys 400ms dwell before engaging`() {
        val tracker = FaceMeteringTracker()
        val tinyFace = SensorRegion(1900, 1400, 2000, 1500) // ~0.08% area
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(tinyFace), sensor, 100L))
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(tinyFace), sensor, 1_000L))

        val hugeFace = SensorRegion(100, 100, 3900, 2900) // ~88% area
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(hugeFace), sensor, 2_000L))

        val portraitFace = SensorRegion(1600, 1000, 2400, 1800) // ~5.3% area
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(portraitFace), sensor, 3_000L))
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(portraitFace), sensor, 3_350L))

        val engaged = tracker.evaluate(listOf(portraitFace), sensor, 3_400L)
        assertTrue(engaged is FaceMeteringUpdate.ApplyRegion)
        val region = (engaged as FaceMeteringUpdate.ApplyRegion).region
        assertEquals(1480, region.left) // 15% padding of 800 = 120
        assertEquals(2520, region.right)
    }

    @Test
    fun `deadband suppresses jitter and emits when face moves significantly after throttle`() {
        val tracker = FaceMeteringTracker()
        val face = SensorRegion(1600, 1000, 2400, 1800)
        tracker.evaluate(listOf(face), sensor, 1_000L)
        assertTrue(tracker.evaluate(listOf(face), sensor, 1_450L) is FaceMeteringUpdate.ApplyRegion)

        // Small jitter (< 6% of 4000 = 240px) even after throttle should be ignored
        val jitterFace = SensorRegion(1680, 1020, 2480, 1820)
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(jitterFace), sensor, 2_500L))

        // Large shift (> 6%) within throttle window is still throttled
        val movedFace = SensorRegion(2200, 1000, 3000, 1800)
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(listOf(movedFace), sensor, 1_800L))

        // Same large shift after throttle interval updates region
        val updated = tracker.evaluate(listOf(movedFace), sensor, 2_200L)
        assertTrue(updated is FaceMeteringUpdate.ApplyRegion)
    }

    @Test
    fun `holds region for 800ms grace period before clearing on face loss`() {
        val tracker = FaceMeteringTracker()
        val face = SensorRegion(1600, 1000, 2400, 1800)
        tracker.evaluate(listOf(face), sensor, 0L)
        assertTrue(tracker.evaluate(listOf(face), sensor, 500L) is FaceMeteringUpdate.ApplyRegion)

        // Face disappears at t=600 -> still within 800ms grace from lastValidSeenMs=500
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(emptyList(), sensor, 1_100L))
        // At t=1300 -> 800ms elapsed since last valid face -> ClearRegion
        assertEquals(FaceMeteringUpdate.ClearRegion, tracker.evaluate(emptyList(), sensor, 1_300L))
        // Subsequent empty frames emit NoChange
        assertEquals(FaceMeteringUpdate.NoChange, tracker.evaluate(emptyList(), sensor, 2_000L))
        assertFalse(tracker.reset())
    }
}
