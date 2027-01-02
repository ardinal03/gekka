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

    private data class FlipState(
        val flipAnimStartMs: Long = 0L,
        val flipSessionActivated: Boolean = false,
        val flipNewFrameArrived: Boolean = false,
        val blurRevealStartMs: Long = 0L
    )

    private val stateLock = Any()
    private var state = FlipState()

    val isActive: Boolean
        get() = synchronized(stateLock) { state.flipAnimStartMs > 0L }

    fun trigger(nowMs: Long) {
        synchronized(stateLock) {
            state = FlipState(flipAnimStartMs = nowMs.coerceAtLeast(1L))
        }
    }

    fun onSessionActivated() {
        synchronized(stateLock) {
            if (state.flipAnimStartMs > 0L) {
                state = state.copy(flipSessionActivated = true)
            }
        }
    }

    /**
     * Marks that a new camera frame has arrived; returns `true` once per flip when the new
     * session has been activated and its first frame arrives so callers can notify listeners.
     */
    fun onNewFrameArrived(): Boolean = synchronized(stateLock) {
        if (state.flipAnimStartMs > 0L && state.flipSessionActivated && !state.flipNewFrameArrived) {
            state = state.copy(flipNewFrameArrived = true)
            true
        } else {
            false
        }
    }

    fun computeFrame(
        nowMs: Long,
        baseX: Int,
        baseY: Int,
        baseW: Int,
        baseH: Int
    ): FrameTransform {
        val snapshot = synchronized(stateLock) { state }
        val flipStart = snapshot.flipAnimStartMs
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

        var revealStart = snapshot.blurRevealStartMs
        if (revealStart == 0L) {
            val readyToReveal = (snapshot.flipNewFrameArrived && elapsedFlip >= FLIP_ANIM_DURATION_MS / 2L) ||
                elapsedFlip >= FLIP_MAX_BLUR_HOLD_MS
            if (readyToReveal) {
                revealStart = nowMs
                synchronized(stateLock) {
                    if (state.flipAnimStartMs == flipStart && state.blurRevealStartMs == 0L) {
                        state = state.copy(blurRevealStartMs = nowMs)
                    }
                }
            }
        }

        val blurAmount: Float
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
                    synchronized(stateLock) {
                        if (state.flipAnimStartMs == flipStart) {
                            state = FlipState()
                        }
                    }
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
        synchronized(stateLock) {
            state = FlipState()
        }
    }

    companion object {
        const val FLIP_ANIM_DURATION_MS = 480L
        const val FLIP_BLUR_IN_MS = 160L
        const val FLIP_BLUR_OUT_MS = 260L
        const val FLIP_MAX_BLUR_HOLD_MS = 1_300L
    }
}
