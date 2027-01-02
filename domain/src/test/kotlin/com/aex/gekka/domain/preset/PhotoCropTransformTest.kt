package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.EditorCropAspect
import com.aex.gekka.domain.model.PhotoCropTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCropTransformTest {

    @Test
    fun `identity transform detects no-op and rotation wraps modulo 4`() {
        assertTrue(PhotoCropTransform.IDENTITY.isIdentity)
        val r1 = PhotoCropTransform.IDENTITY.rotatedClockwise()
        assertFalse(r1.isIdentity)
        assertEquals(1, r1.normalizedQuarterTurns)
        val r4 = r1.rotatedClockwise().rotatedClockwise().rotatedClockwise()
        assertTrue(r4.isIdentity)
        assertEquals(0, r4.normalizedQuarterTurns)
    }

    @Test
    fun `straighten scale grows monotonically to prevent black corners and clamps safely`() {
        assertEquals(1f, PhotoCropTransform.computeInscribedScale(4000, 3000, 0f), 0.0001f)
        val scale5 = PhotoCropTransform.computeInscribedScale(4000, 3000, 5f)
        val scale15 = PhotoCropTransform.computeInscribedScale(4000, 3000, 15f)
        assertTrue(scale5 > 1.05f)
        assertTrue(scale15 > scale5)

        val clamped = PhotoCropTransform(straightenDegrees = 99f).normalized()
        assertEquals(45f, clamped.straightenDegrees, 0.001f)
    }

    @Test
    fun `center crop respects source orientation for landscape and portrait photos`() {
        // Landscape 4000x3000 cropped to 1:1 -> 3000x3000
        val expected1x1 = 3000 to 3000
        val actual1x1 = PhotoCropTransform.computeCenterCropBounds(4000, 3000, EditorCropAspect.RATIO_1_1)
        assertEquals(actual1x1, expected1x1)
        // Landscape 4000x3000 cropped to 16:9 -> 4000x2250
        val expectedLandscape16x9 = 4000 to 2250
        val actualLandscape16x9 = PhotoCropTransform.computeCenterCropBounds(4000, 3000, EditorCropAspect.RATIO_16_9)
        assertEquals(actualLandscape16x9, expectedLandscape16x9)
        // Portrait 3000x4000 cropped to 16:9 -> 2250x4000
        val expectedPortrait16x9 = 2250 to 4000
        val actualPortrait16x9 = PhotoCropTransform.computeCenterCropBounds(3000, 4000, EditorCropAspect.RATIO_16_9)
        assertEquals(actualPortrait16x9, expectedPortrait16x9)
        // Original keeps exact dimensions
        val expectedOriginal = 3000 to 4000
        val actualOriginal = PhotoCropTransform.computeCenterCropBounds(3000, 4000, EditorCropAspect.ORIGINAL)
        assertEquals(actualOriginal, expectedOriginal)
    }

    @Test
    fun `horizontal flip toggles identity cleanly and obeys D4 composition with 90 degree turns`() {
        val flipped = PhotoCropTransform.IDENTITY.flippedHorizontally()
        assertFalse(flipped.isIdentity)
        assertTrue(flipped.flipHorizontal)
        assertEquals(0, flipped.normalizedQuarterTurns)
        assertTrue(flipped.flippedHorizontally().isIdentity)

        // Rotate 90 CW then horizontal screen-space flip -> pre-flip + 270 CW (3 turns)
        val rotThenFlip = PhotoCropTransform.IDENTITY.rotatedClockwise().flippedHorizontally()
        assertTrue(rotThenFlip.flipHorizontal)
        assertEquals(3, rotThenFlip.normalizedQuarterTurns)
        // Flipping horizontally again cancels the screen-space flip back to 90 CW
        val restored = rotThenFlip.flippedHorizontally()
        assertFalse(restored.flipHorizontal)
        assertEquals(1, restored.normalizedQuarterTurns)

        // Straightened photo negates tilt angle on horizontal flip so screen-space mirror is exact
        val tilted = PhotoCropTransform(straightenDegrees = 7.5f)
        val flippedTilted = tilted.flippedHorizontally()
        assertEquals(-7.5f, flippedTilted.straightenDegrees, 0.001f)
        assertEquals(7.5f, flippedTilted.flippedHorizontally().straightenDegrees, 0.001f)
    }
}
