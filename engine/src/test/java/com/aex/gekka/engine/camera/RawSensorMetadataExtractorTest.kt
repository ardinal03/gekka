package com.aex.gekka.engine.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RawSensorMetadataExtractorTest {

    @Test
    fun `normalizeWbGains normalizes green to 1_0 and clamps extremes`() {
        val gains = RawSensorMetadataExtractor.normalizeWbGains(
            rNeutral = 0.5f,
            gNeutral = 1.0f,
            bNeutral = 0.625f
        )
        assertEquals(2.0f, gains[0], 0.001f)
        assertEquals(1.0f, gains[1], 0.001f)
        assertEquals(1.6f, gains[2], 0.001f)
    }

    @Test
    fun `computeCameraToLinearSrgbMatrix inverts colorTransform when forwardMatrix absent`() {
        val identity = floatArrayOf(
            1f, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        )
        val matrix = RawSensorMetadataExtractor.computeCameraToLinearSrgbMatrix(
            forwardMatrix = null,
            colorTransform = identity
        )
        assertEquals(9, matrix.size)
        // Row sums of XYZ D50 -> Linear sRGB are ~1.0 for white preservation
        val row0Sum = matrix[0] + matrix[1] + matrix[2]
        val row1Sum = matrix[3] + matrix[4] + matrix[5]
        val row2Sum = matrix[6] + matrix[7] + matrix[8]
        assertTrue(kotlin.math.abs(row0Sum - 1.0f) < 0.1f)
        assertTrue(kotlin.math.abs(row1Sum - 1.0f) < 0.1f)
        assertTrue(kotlin.math.abs(row2Sum - 1.0f) < 0.3f)
        assertNotNull(RawSensorMetadataExtractor.invert3x3(matrix))
    }

    @Test
    fun `invert3x3 returns null for NaN or Infinity matrix elements`() {
        val nanMatrix = floatArrayOf(
            Float.NaN, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        )
        val infMatrix = floatArrayOf(
            Float.POSITIVE_INFINITY, 0f, 0f,
            0f, 1f, 0f,
            0f, 0f, 1f
        )
        assertNull(RawSensorMetadataExtractor.invert3x3(nanMatrix))
        assertNull(RawSensorMetadataExtractor.invert3x3(infMatrix))
    }
}
