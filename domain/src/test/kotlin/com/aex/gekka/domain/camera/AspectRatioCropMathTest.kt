package com.aex.gekka.domain.camera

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
        val expectedMatch = CenterCropScale(1f, 1f)
        val actualMatch = AspectRatioCropMath.computeCenterCropScale(1080, 1920, 720, 1280)
        assertEquals(actualMatch, expectedMatch)

        val expectedInvalid = CenterCropScale(1f, 1f)
        val actualInvalid = AspectRatioCropMath.computeCenterCropScale(0, 1920, 1080, 1920)
        assertEquals(actualInvalid, expectedInvalid)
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

    @Test
    fun `center crops still photos to 9x16, 1x1, and inverted landscape 16x9 cleanly`() {
        // Portrait 3:4 (3000x4000) -> 3:4 identity
        val expected3x4 = PixelCropRect(0, 0, 3000, 4000)
        val actual3x4 = AspectRatioCropMath.computeStillCropRect(3000, 4000, 3f / 4f)
        assertEquals(actual3x4, expected3x4)
        // Portrait 3:4 (3000x4000) -> 1:1 square (3000x3000 centered)
        val expected1x1 = PixelCropRect(0, 500, 3000, 3000)
        val actual1x1 = AspectRatioCropMath.computeStillCropRect(3000, 4000, 1f)
        assertEquals(actual1x1, expected1x1)
        // Portrait 3:4 (3000x4000) -> 9:16 (2250x4000 centered)
        val expected9x16 = PixelCropRect(375, 0, 2250, 4000)
        val actual9x16 = AspectRatioCropMath.computeStillCropRect(3000, 4000, 9f / 16f)
        assertEquals(actual9x16, expected9x16)
        // Landscape 4:3 (4000x3000) with 9:16 portrait target -> natural 16:9 landscape (4000x2250)
        val expectedLandscape16x9 = PixelCropRect(0, 375, 4000, 2250)
        val actualLandscape16x9 = AspectRatioCropMath.computeStillCropRect(4000, 3000, 9f / 16f)
        assertEquals(actualLandscape16x9, expectedLandscape16x9)
        // Portrait 3:4 (3000x4000) -> 3:2 film ratio (2666x4000 centered)
        val expected2x3 = PixelCropRect(167, 0, 2666, 4000)
        val actual2x3 = AspectRatioCropMath.computeStillCropRect(3000, 4000, 2f / 3f)
        assertEquals(actual2x3, expected2x3)
        // Landscape 4:3 (4000x3000) with 2:3 portrait target -> natural 3:2 landscape (4000x2666)
        val expectedLandscape3x2 = PixelCropRect(0, 167, 4000, 2666)
        val actualLandscape3x2 = AspectRatioCropMath.computeStillCropRect(4000, 3000, 2f / 3f)
        assertEquals(actualLandscape3x2, expectedLandscape3x2)
    }
}
