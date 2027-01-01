package com.aex.gekka.engine.shader

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure state/math driver for the 2-phase vertical 3D camera-flip + frosted blur reveal animation:
 * 1. Folds & unfolds vertically ([FLIP_ANIM_DURATION_MS]) while ramping into frosted blur.
 * 2. Holds frosted blur across Camera2 sensor/extension handoff (up to [FLIP_MAX_BLUR_HOLD_MS]).
 * 3. Smoothly pulls focus back to crystal sharp ([FLIP_BLUR_OUT_MS]) once the new lens delivers its first frame.
 */
internal class ViewfinderFlipAnimator {

    internal data class FrameTransform(
        val viewportX: Int,
        val viewportY: Int,
        val viewportWidth: Int,
        val viewportHeight: Int,
        val blurAmount: Float,
        val exposureDelta: Float
    )

    @Volatile
    private var flipAnimStartMs: Long = 0L

    @Volatile
    private var flipSessionActivated: Boolean = false

    @Volatile
    private var flipNewFrameArrived: Boolean = false

    @Volatile
    private var blurRevealStartMs: Long = 0L

    val isActive: Boolean
        get() = flipAnimStartMs > 0L

    fun trigger(nowMs: Long) {
        flipAnimStartMs = nowMs.coerceAtLeast(1L)
        flipSessionActivated = false
        flipNewFrameArrived = false
        blurRevealStartMs = 0L
    }

    fun onSessionActivated() {
        if (flipAnimStartMs > 0L) {
            flipSessionActivated = true
        }
    }

    /**
     * Marks that a new camera frame has arrived; returns `true` once per flip when the new
     * session has been activated and its first frame arrives so callers can notify listeners.
     */
    fun onNewFrameArrived(): Boolean {
        if (flipAnimStartMs > 0L && flipSessionActivated && !flipNewFrameArrived) {
            flipNewFrameArrived = true
            return true
        }
        return false
    }

    fun computeFrame(
        nowMs: Long,
        baseX: Int,
        baseY: Int,
        baseW: Int,
        baseH: Int
    ): FrameTransform {
        val flipStart = flipAnimStartMs
        if (flipStart <= 0L) {
            return FrameTransform(
                viewportX = baseX,
                viewportY = baseY,
                viewportWidth = baseW,
                viewportHeight = baseH,
                blurAmount = 0f,
                exposureDelta = 0f
            )
        }

        val elapsedFlip = (nowMs - flipStart).coerceAtLeast(0L)
        var drawW = baseW
        var drawH = baseH
        var drawX = baseX
        var drawY = baseY
        var exposureDelta = 0f

        if (elapsedFlip < FLIP_ANIM_DURATION_MS) {
            val t = elapsedFlip.toFloat() / FLIP_ANIM_DURATION_MS.toFloat()
            val eased = if (t < 0.5f) {
                4f * t * t * t
            } else {
                val f = -2f * t + 2f
                1f - (f * f * f) / 2f
            }
            val angle = eased * PI
            val scaleY = abs(cos(angle)).toFloat().coerceAtLeast(0.03f)
            val foldDepth = sin(angle).toFloat()
            val scaleX = 1f - 0.06f * foldDepth
            drawW = (baseW * scaleX).roundToInt().coerceAtLeast(2)
            drawH = (baseH * scaleY).roundToInt().coerceAtLeast(2)
            drawX = baseX + (baseW - drawW) / 2
            drawY = baseY + (baseH - drawH) / 2
            exposureDelta = -foldDepth * 0.72f
        }

        if (blurRevealStartMs == 0L) {
            val readyToReveal = (flipNewFrameArrived && elapsedFlip >= FLIP_ANIM_DURATION_MS / 2L) ||
                elapsedFlip >= FLIP_MAX_BLUR_HOLD_MS
            if (readyToReveal) {
                blurRevealStartMs = nowMs
            }
        }

        val blurAmount: Float
        val revealStart = blurRevealStartMs
        if (revealStart == 0L) {
            val rampT = (elapsedFlip.toFloat() / FLIP_BLUR_IN_MS.toFloat()).coerceIn(0f, 1f)
            val inv = 1f - rampT
            blurAmount = 1f - inv * inv * inv
        } else {
            val revealElapsed = (nowMs - revealStart).coerceAtLeast(0L)
            if (revealElapsed < FLIP_BLUR_OUT_MS) {
                val outT = revealElapsed.toFloat() / FLIP_BLUR_OUT_MS.toFloat()
                val inv = 1f - outT
                blurAmount = inv * inv * inv
            } else {
                blurAmount = 0f
                if (elapsedFlip >= FLIP_ANIM_DURATION_MS) {
                    reset()
                }
            }
        }

        return FrameTransform(
            viewportX = drawX,
            viewportY = drawY,
            viewportWidth = drawW,
            viewportHeight = drawH,
            blurAmount = blurAmount,
            exposureDelta = exposureDelta
        )
    }

    fun reset() {
        flipAnimStartMs = 0L
        flipSessionActivated = false
        flipNewFrameArrived = false
        blurRevealStartMs = 0L
    }

    companion object {
        const val FLIP_ANIM_DURATION_MS = 480L
        const val FLIP_BLUR_IN_MS = 160L
        const val FLIP_BLUR_OUT_MS = 260L
        const val FLIP_MAX_BLUR_HOLD_MS = 1_300L
    }
}
