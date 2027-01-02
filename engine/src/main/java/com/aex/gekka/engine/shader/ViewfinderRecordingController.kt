package com.aex.gekka.engine.shader

import android.opengl.Matrix
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.engine.video.EglRecordingSurface

/**
 * Manages the secondary [EglRecordingSurface] lifecycle, monotonic PTS pacing, and unmirroring
 * crop transform strictly on the GL thread.
 */
internal class ViewfinderRecordingController {

    private var recordingSurface: EglRecordingSurface? = null
    private var lastVideoPtsNs: Long = 0L
    private var recordingOrientationHint: Int = 0
    private val cropMatrix = FloatArray(16)
    private val finalTexMatrix = FloatArray(16)

    @Volatile
    private var isRecordingPaused: Boolean = false

    val activeWidth: Int?
        get() = recordingSurface?.width

    val activeHeight: Int?
        get() = recordingSurface?.height

    fun onContextLost() {
        recordingSurface?.releaseOnGlThread()
        recordingSurface = null
        isRecordingPaused = false
    }

    fun attachOnGlThread(
        surface: Surface,
        width: Int,
        height: Int,
        orientationHint: Int
    ): Boolean {
        recordingSurface?.releaseOnGlThread()
        lastVideoPtsNs = 0L
        recordingOrientationHint = orientationHint
        isRecordingPaused = true
        val next = EglRecordingSurface(surface, width, height)
        return if (next.initOnGlThread()) {
            recordingSurface = next
            true
        } else {
            recordingSurface = null
            false
        }
    }

    fun detachOnGlThread() {
        recordingSurface?.releaseOnGlThread()
        recordingSurface = null
        lastVideoPtsNs = 0L
        isRecordingPaused = false
    }

    fun setPaused(paused: Boolean) {
        isRecordingPaused = paused
    }

    fun renderFrameIfActive(
        sourceUprightWidth: Int,
        sourceUprightHeight: Int,
        stagedIsFrontFacing: Boolean,
        mirrorFrontCamera: Boolean,
        rawTexMatrix: FloatArray,
        baseGrade: ResolvedShaderGrade,
        elapsedSec: Float,
        glRenderer: PresetGlRenderer
    ) {
        val rec = recordingSurface ?: return
        if (isRecordingPaused) return

        val nowMono = System.nanoTime()
        val pts = if (lastVideoPtsNs > 0L && nowMono <= lastVideoPtsNs) {
            lastVideoPtsNs + 1_000L
        } else {
            nowMono
        }
        lastVideoPtsNs = pts

        val unmirrorFront = stagedIsFrontFacing && !mirrorFrontCamera
        val normOrient = ((recordingOrientationHint % 360) + 360) % 360
        val flipU = unmirrorFront && (normOrient == 0 || normOrient == 180)
        val flipV = unmirrorFront && (normOrient == 90 || normOrient == 270)

        val crop = AspectRatioCropMath.computeCenterCropScale(
            sourceWidth = sourceUprightWidth,
            sourceHeight = sourceUprightHeight,
            targetWidth = rec.width,
            targetHeight = rec.height
        )
        Matrix.setIdentityM(cropMatrix, 0)
        Matrix.translateM(cropMatrix, 0, 0.5f, 0.5f, 0f)
        Matrix.scaleM(
            cropMatrix,
            0,
            if (flipU) -crop.scaleU else crop.scaleU,
            if (flipV) -crop.scaleV else crop.scaleV,
            1f
        )
        Matrix.translateM(cropMatrix, 0, -0.5f, -0.5f, 0f)
        Matrix.multiplyMM(finalTexMatrix, 0, rawTexMatrix, 0, cropMatrix, 0)

        rec.renderFrameOnGlThread(pts) {
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
                grade = baseGrade,
                viewportWidth = rec.width,
                viewportHeight = rec.height,
                timeSec = elapsedSec,
                useRecordingHalationPass = true
            )
        }
    }
}
