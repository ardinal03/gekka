package com.aex.noctis.domain.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AspectRatioCropMathTest {

    @Test
    fun `center crops 4x3 camera feed onto tall 19_5x9 viewfinder without stretching`() {
        // Portrait upright 4:3 buffer = 1080x1440 (aspect 0.75) on S25 Ultra 1080x2340 (aspect ~0.4615)
        val (scaleU, scaleV) = AspectRatioCropMath.computeCenterCropScale(
            sourceWidth = 1080,
            sourceHeight = 1440,
            targetWidth = 1080,
            targetHeight = 2340
        )
        assertTrue("Expected horizontal crop (scaleU < 1f), got $scaleU", scaleU < 1f)
        assertEquals(1f, scaleV, 0.0001f)
        assertEquals(0.6154f, scaleU, 0.005f)
    }

    @Test
    fun `center crops wider target vertically when source is taller than target`() {
        // Source 9:16 portrait (1080x1920) -> Target 3:4 portrait (1080x1440)
        val (scaleU, scaleV) = AspectRatioCropMath.computeCenterCropScale(
            sourceWidth = 1080,
            sourceHeight = 1920,
            targetWidth = 1080,
            targetHeight = 1440
        )
        assertEquals(1f, scaleU, 0.0001f)
        assertEquals(0.75f, scaleV, 0.0001f)
    }

    @Test
    fun `returns identity scale when aspect ratios match or dimensions invalid`() {
        assertEquals(
            CenterCropScale(1f, 1f),
            AspectRatioCropMath.computeCenterCropScale(1080, 1920, 720, 1280)
        )
        assertEquals(
            CenterCropScale(1f, 1f),
            AspectRatioCropMath.computeCenterCropScale(0, 1920, 1080, 1920)
        )
    }

    @Test
    fun `computes upright JPEG orientation for back and front cameras across rotations`() {
        // Official Camera2 formula for clockwise device orientation:
        // Back sensor mounted at 90 deg: (sensor + device) % 360
        assertEquals(90, AspectRatioCropMath.computeJpegOrientation(90, 0, isFrontFacing = false))
        assertEquals(180, AspectRatioCropMath.computeJpegOrientation(90, 90, isFrontFacing = false))
        assertEquals(270, AspectRatioCropMath.computeJpegOrientation(90, 180, isFrontFacing = false))
        assertEquals(0, AspectRatioCropMath.computeJpegOrientation(90, 270, isFrontFacing = false))

        // Front sensor mounted at 270 deg: (sensor - device + 360) % 360
        assertEquals(270, AspectRatioCropMath.computeJpegOrientation(270, 0, isFrontFacing = true))
        assertEquals(180, AspectRatioCropMath.computeJpegOrientation(270, 90, isFrontFacing = true))
        assertEquals(90, AspectRatioCropMath.computeJpegOrientation(270, 180, isFrontFacing = true))
        assertEquals(0, AspectRatioCropMath.computeJpegOrientation(270, 270, isFrontFacing = true))
    }
}
