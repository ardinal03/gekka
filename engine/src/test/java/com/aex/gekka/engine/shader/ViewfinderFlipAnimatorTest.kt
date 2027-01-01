package com.aex.gekka.engine.shader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewfinderFlipAnimatorTest {

    @Test
    fun `idle animator returns base viewport with zero blur and zero exposure delta`() {
        val animator = ViewfinderFlipAnimator()
        assertFalse(animator.isActive)

        val frame = animator.computeFrame(nowMs = 1_000L, baseX = 10, baseY = 20, baseW = 1080, baseH = 1440)
        assertEquals(10, frame.viewportX)
        assertEquals(20, frame.viewportY)
        assertEquals(1080, frame.viewportWidth)
        assertEquals(1440, frame.viewportHeight)
        assertEquals(0f, frame.blurAmount, 0.0001f)
        assertEquals(0f, frame.exposureDelta, 0.0001f)
    }

    @Test
    fun `trigger ramps blur in and folds viewport during animation`() {
        val animator = ViewfinderFlipAnimator()
        animator.trigger(nowMs = 1_000L)
        assertTrue(animator.isActive)

        val midFold = animator.computeFrame(nowMs = 1_160L, baseX = 0, baseY = 0, baseW = 1000, baseH = 1400)
        assertEquals(1f, midFold.blurAmount, 0.0001f)
        assertTrue(midFold.viewportHeight < 1400)
        assertTrue(midFold.exposureDelta < 0f)
    }

    @Test
    fun `new frame after session activation triggers settle once and blurs out`() {
        val animator = ViewfinderFlipAnimator()
        animator.trigger(nowMs = 1_000L)
        assertFalse(animator.onNewFrameArrived())

        animator.onSessionActivated()
        assertTrue(animator.onNewFrameArrived())
        assertFalse(animator.onNewFrameArrived())

        // Past half duration -> reveal starts
        val revealStart = animator.computeFrame(nowMs = 1_300L, baseX = 0, baseY = 0, baseW = 1000, baseH = 1400)
        assertEquals(1f, revealStart.blurAmount, 0.0001f)
        assertTrue(animator.isActive)

        // After flip duration + blur out -> settles to inactive
        val settled = animator.computeFrame(nowMs = 1_700L, baseX = 0, baseY = 0, baseW = 1000, baseH = 1400)
        assertEquals(0f, settled.blurAmount, 0.0001f)
        assertFalse(animator.isActive)
    }

    @Test
    fun `blur hold watchdog releases blur even if no new frame arrives`() {
        val animator = ViewfinderFlipAnimator()
        animator.trigger(nowMs = 1_000L)

        // At max hold timeout, blur reveal begins
        val atHold = animator.computeFrame(
            nowMs = 1_000L + ViewfinderFlipAnimator.FLIP_MAX_BLUR_HOLD_MS,
            baseX = 0,
            baseY = 0,
            baseW = 1000,
            baseH = 1400
        )
        assertEquals(1f, atHold.blurAmount, 0.0001f)
        assertTrue(animator.isActive)

        // After blur-out completes, animator resets
        val afterTimeout = animator.computeFrame(
            nowMs = 1_000L + ViewfinderFlipAnimator.FLIP_MAX_BLUR_HOLD_MS + ViewfinderFlipAnimator.FLIP_BLUR_OUT_MS + 10L,
            baseX = 0,
            baseY = 0,
            baseW = 1000,
            baseH = 1400
        )
        assertEquals(0f, afterTimeout.blurAmount, 0.0001f)
        assertFalse(animator.isActive)
    }
}
