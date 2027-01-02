package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import com.aex.gekka.domain.model.ResolvedShaderGrade
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Coordinates 1-shot raw/graded FBO snapshots and [ViewfinderFreezeBuffer] capture/blit on the
 * GL thread.
 */
internal class ViewfinderSnapshotDelegate {

    private val freezeBuffer = ViewfinderFreezeBuffer()
    private val snapshotCapturer = PreviewSnapshotCapturer()
    private val gradedSnapshotCapturer = PreviewSnapshotCapturer()

    @Volatile
    private var pendingSnapshotEdgePx: Int = 144
    private val pendingSnapshotCallback = AtomicReference<((Bitmap?) -> Unit)?>(null)

    @Volatile
    private var pendingGradedSnapshotMaxEdgePx: Int = 1920
    private val pendingGradedSnapshotCallback = AtomicReference<((Bitmap?) -> Unit)?>(null)

    fun onContextLost() {
        cancelPendingSnapshots()
        freezeBuffer.onContextLost()
        snapshotCapturer.onContextLost()
        gradedSnapshotCapturer.onContextLost()
    }

    fun requestRawSnapshot(edgePx: Int, onCaptured: (Bitmap?) -> Unit) {
        pendingSnapshotEdgePx = edgePx.coerceIn(64, 256)
        pendingSnapshotCallback.getAndSet(onCaptured)?.invoke(null)
    }

    fun requestGradedSnapshot(maxEdgePx: Int, onCaptured: (Bitmap?) -> Unit) {
        pendingGradedSnapshotMaxEdgePx = maxEdgePx.coerceIn(480, 1920)
        pendingGradedSnapshotCallback.getAndSet(onCaptured)?.invoke(null)
    }

    fun cancelPendingSnapshots() {
        pendingSnapshotCallback.getAndSet(null)?.invoke(null)
        pendingGradedSnapshotCallback.getAndSet(null)?.invoke(null)
    }

    fun blitFreezeIfAvailable(x: Int, y: Int, w: Int, h: Int): Boolean =
        freezeBuffer.blitToScreenOnGlThread(x, y, w, h)

    fun captureOptionalSnapshots(
        baseW: Int,
        baseH: Int,
        recordingW: Int?,
        recordingH: Int?,
        baseGrade: ResolvedShaderGrade,
        elapsedSec: Float,
        glRenderer: PresetGlRenderer,
        computeMatrix: (targetW: Int, targetH: Int) -> FloatArray
    ) {
        pendingSnapshotCallback.getAndSet(null)?.let { snapCb ->
            val edge = pendingSnapshotEdgePx
            val texMatrix = computeMatrix(edge, edge)
            val snapshot = snapshotCapturer.captureOnGlThread(edge) { w, h ->
                glRenderer.drawNeutralFrame(
                    texMatrix = texMatrix,
                    viewportWidth = w,
                    viewportHeight = h
                )
            }
            snapCb(snapshot)
        }

        pendingGradedSnapshotCallback.getAndSet(null)?.let { gradedSnapCb ->
            val maxEdge = pendingGradedSnapshotMaxEdgePx
            val refW = (recordingW ?: baseW).coerceAtLeast(1)
            val refH = (recordingH ?: baseH).coerceAtLeast(1)
            val [snapW, snapH] = if (refH >= refW) {
                val h = maxEdge.coerceAtMost(1920)
                val w = ((h.toFloat() * refW.toFloat() / refH.toFloat()).roundToInt())
                    .coerceIn(64, 1920)
                w to h
            } else {
                val w = maxEdge.coerceAtMost(1920)
                val h = ((w.toFloat() * refH.toFloat() / refW.toFloat()).roundToInt())
                    .coerceIn(64, 1920)
                w to h
            }
            val texMatrix = computeMatrix(snapW, snapH)
            val snapshot = gradedSnapshotCapturer.captureRectOnGlThread(snapW, snapH) { w, h, fboId ->
                glRenderer.drawFrame(
                    texMatrix = texMatrix,
                    grade = baseGrade,
                    viewportWidth = w,
                    viewportHeight = h,
                    timeSec = elapsedSec,
                    restoreFboId = fboId
                )
            }
            gradedSnapCb(snapshot)
        }
    }

    fun captureFreezeFrameOnGlThread(
        targetW: Int,
        targetH: Int,
        activeGrade: ResolvedShaderGrade,
        elapsedSec: Float,
        glRenderer: PresetGlRenderer,
        texMatrix: FloatArray
    ) {
        freezeBuffer.captureOnGlThread(targetW, targetH) { snapW, snapH, boundFboId ->
            glRenderer.drawFrame(
                texMatrix = texMatrix,
                grade = activeGrade,
                viewportWidth = snapW,
                viewportHeight = snapH,
                timeSec = elapsedSec,
                viewportX = 0,
                viewportY = 0,
                blurAmount = 0f,
                restoreFboId = boundFboId
            )
        }
    }

    fun releaseGradedCapturerOnGlThread() {
        gradedSnapshotCapturer.releaseOnGlThread()
    }

    fun releaseAllOnGlThread() {
        cancelPendingSnapshots()
        freezeBuffer.releaseOnGlThread()
        snapshotCapturer.releaseOnGlThread()
        gradedSnapshotCapturer.releaseOnGlThread()
    }
}
