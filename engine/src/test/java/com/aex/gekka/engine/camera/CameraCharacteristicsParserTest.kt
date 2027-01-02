package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraCharacteristicsParserTest {

    @Test
    fun `parse null characteristics returns safe hardware fallback defaults`() {
        val snapshot = CameraCharacteristicsParser.parse(null)

        assertNull(snapshot.sensorActiveArray)
        assertEquals(90, snapshot.sensorOrientationDegrees)
        assertEquals(0, snapshot.maxAfRegions)
        assertEquals(0, snapshot.maxAeRegions)
        assertFalse(snapshot.supportsOis)
        assertFalse(snapshot.supportsVideoStabilization)
        assertFalse(snapshot.supportsPreviewStabilization)
        assertTrue(snapshot.supportsEdgeOff)
        assertFalse(snapshot.supportsContinuousVideoAf)
        assertTrue(snapshot.supportsAutoAf)
        assertTrue(snapshot.supportsAeLock)
        assertEquals(-2..2, snapshot.evRange)
        assertEquals(50..3200, snapshot.isoRange)
        assertEquals(250_000L..1_000_000_000L, snapshot.shutterRange)
        assertEquals(10.0f, snapshot.maxFocusDiopters, 0.001f)
        assertFalse(snapshot.hasFlashUnit)
        assertEquals(CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF, snapshot.faceDetectMode)
        assertTrue(snapshot.fpsRanges.isEmpty())
    }
}
