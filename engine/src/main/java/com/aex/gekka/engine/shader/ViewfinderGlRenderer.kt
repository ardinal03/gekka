package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES30
import android.opengl.GLSurfaceView.Renderer
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import timber.log.Timber
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 3.2 [Renderer] for [GekkaViewfinderSurface].
 * All GL resources and draw calls stay strictly on the `GLSurfaceView` GL thread.
 */
internal class ViewfinderGlRenderer(
    private val host: HostCallbacks
) : Renderer {

    internal interface HostCallbacks {
        fun requestRender()
        fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int)
        fun onRecordingSurfaceActiveChanged(active: Boolean)
        fun isResumeWarmupActive(): Boolean
        fun onWarmupFrameArrived()
        fun consumePendingRecordingDetach(): Boolean
        fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit)
        fun getLastUploadedLut(): CubeLutData?
    }

    private val glRenderer = PresetGlRenderer()
    private val snapshotDelegate = ViewfinderSnapshotDelegate()
    private val recordingController = ViewfinderRecordingController()
    private val flipAnimator = ViewfinderFlipAnimator()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var mirrorFrontCamera: Boolean = true

    @Volatile
    var onFlipSettled: (() -> Unit)? = null

    private data class StagedBufferSize(
        val width: Int,
        val height: Int,
        val isFrontFacing: Boolean
    )

    @Volatile
    private var stagedIsFrontFacing: Boolean = false

    private val surfaceTextureLock = Any()

    @Volatile
    private var surfaceTexture: SurfaceTexture? = null

    @Volatile
    private var lastAttachedSurfaceTexture: SurfaceTexture? = null

    @Volatile
    private var lastAttachedWidth: Int = 0

    @Volatile
    private var lastAttachedHeight: Int = 0

    private var lastConsumedCameraTimestampNs: Long = Long.MIN_VALUE
    private val rawTexMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val cropMatrix = FloatArray(16)
    private val finalTexMatrix = FloatArray(16)

    @Volatile
    private var sourceUprightWidth: Int = 1080

    @Volatile
    private var sourceUprightHeight: Int = 1440

    private val pendingBufferSize = AtomicReference<StagedBufferSize?>(null)

    @Volatile
    private var hasEverReceivedFrame: Boolean = false

    @Volatile
    private var viewportWidth = 0

    @Volatile
    private var viewportHeight = 0

    private data class FramingRect(
        val leftPx: Int,
        val topPx: Int,
        val widthPx: Int,
        val heightPx: Int
    )

    private val framingRectRef = AtomicReference<FramingRect?>(null)

    fun updateFramingRect(leftPx: Int, topPx: Int, widthPx: Int, heightPx: Int): Boolean {
        val next = FramingRect(leftPx, topPx, widthPx, heightPx)
        if (framingRectRef.get() == next) return false
        framingRectRef.set(next)
        return true
    }

    private val startMs = SystemClock.elapsedRealtime()

    @Volatile
    var activeGrade: ResolvedShaderGrade = SliderMapper.resolveGrade(BuiltInPresets.DEFAULT)

    @Volatile
    var powerPolicy: ViewfinderPowerPolicy = ViewfinderPowerPolicy.FULL_POWER

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        recordingController.onContextLost()
        host.onRecordingSurfaceActiveChanged(false)
        snapshotDelegate.onContextLost()
        synchronized(surfaceTextureLock) {
            surfaceTexture?.setOnFrameAvailableListener(null)
            surfaceTexture?.release()
            surfaceTexture = null
            lastAttachedSurfaceTexture = null
            lastAttachedWidth = 0
            lastAttachedHeight = 0
        }

        val oesTexId = glRenderer.onGlContextCreated()
        lastConsumedCameraTimestampNs = Long.MIN_VALUE
        hasEverReceivedFrame = false
        val st = SurfaceTexture(oesTexId).apply {
            setOnFrameAvailableListener {
                host.requestRender()
            }
        }
        synchronized(surfaceTextureLock) {
            surfaceTexture = st
        }
        host.consumePendingRecordingDetach()
        host.flushPendingLutUpload { /* clear pending flag; re-apply below */ }
        host.getLastUploadedLut()?.let { glRenderer.setActiveLut(it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        viewportWidth = w
        viewportHeight = h
        val st = synchronized(surfaceTextureLock) {
            val current = surfaceTexture ?: return@synchronized null
            if (lastAttachedSurfaceTexture === current &&
                lastAttachedWidth == w &&
                lastAttachedHeight == h
            ) {
                return@synchronized null
            }
            lastAttachedSurfaceTexture = current
            lastAttachedWidth = w
            lastAttachedHeight = h
            current
        } ?: return
        host.onSurfaceAvailable(st, w, h)
    }

    fun stageCameraBufferSize(uprightW: Int, uprightH: Int, isFrontFacing: Boolean) {
        if (!hasEverReceivedFrame) {
            sourceUprightWidth = uprightW
            sourceUprightHeight = uprightH
            stagedIsFrontFacing = isFrontFacing
            pendingBufferSize.set(null)
            host.requestRender()
        } else if (uprightW != sourceUprightWidth ||
            uprightH != sourceUprightHeight ||
            isFrontFacing != stagedIsFrontFacing
        ) {
            pendingBufferSize.set(StagedBufferSize(uprightW, uprightH, isFrontFacing))
        } else {
            pendingBufferSize.set(null)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (host.consumePendingRecordingDetach()) {
            detachRecordingOnGlThread()
        }
        host.flushPendingLutUpload { lutData ->
            glRenderer.setActiveLut(lutData)
        }
        var frameUpdated = false
        val hasSurface = synchronized(surfaceTextureLock) {
            val st = surfaceTexture ?: return@synchronized false
            try {
                st.updateTexImage()
                st.getTransformMatrix(rawTexMatrix)
                val ts = st.timestamp
                if (ts != 0L && ts != lastConsumedCameraTimestampNs) {
                    lastConsumedCameraTimestampNs = ts
                    frameUpdated = true
                    hasEverReceivedFrame = true
                    pendingBufferSize.getAndSet(null)?.let { staged ->
                        sourceUprightWidth = staged.width
                        sourceUprightHeight = staged.height
                        stagedIsFrontFacing = staged.isFrontFacing
                    }
                }
            } catch (e: IllegalStateException) {
                Timber.d(e, "Skipped transient SurfaceTexture frame update during teardown")
            }
            true
        }
        if (!hasSurface) return

        val policy = powerPolicy
        val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
        val baseGrade = activeGrade
        val grade = when {
            policy.pauseHeavyPreviewFx -> baseGrade.copy(
                halation = 0f,
                grain = 0f,
                clarity = 0f,
                chromaticAberration = 0f
            )
            policy.disablePreviewGlow -> baseGrade.copy(halation = 0f)
            else -> baseGrade
        }
        val vw = viewportWidth.coerceAtLeast(1)
        val vh = viewportHeight.coerceAtLeast(1)

        GLES30.glViewport(0, 0, vw, vh)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val framing = framingRectRef.get()
        val fw = framing?.widthPx ?: 0
        val fh = framing?.heightPx ?: 0
        val baseW: Int
        val baseH: Int
        val baseX: Int
        val baseY: Int
        if (framing != null && fw > 0 && fh > 0) {
            baseW = fw.coerceIn(1, vw)
            baseH = fh.coerceIn(1, vh)
            baseX = framing.leftPx.coerceIn(0, (vw - baseW).coerceAtLeast(0))
            val clampedTop = framing.topPx.coerceIn(0, (vh - baseH).coerceAtLeast(0))
            baseY = (vh - (clampedTop + baseH)).coerceAtLeast(0)
        } else {
            baseW = vw
            baseH = vh
            baseX = 0
            baseY = 0
        }

        if (host.isResumeWarmupActive()) {
            if (frameUpdated) {
                host.onWarmupFrameArrived()
            }
            if (host.isResumeWarmupActive() &&
                snapshotDelegate.blitFreezeIfAvailable(baseX, baseY, baseW, baseH)
            ) {
                return
            }
        }

        val nowMs = SystemClock.elapsedRealtime()
        if (frameUpdated && flipAnimator.onNewFrameArrived()) {
            onFlipSettled?.let { listener -> mainHandler.post(listener) }
        }
        val flipTransform = flipAnimator.computeFrame(
            nowMs = nowMs,
            baseX = baseX,
            baseY = baseY,
            baseW = baseW,
            baseH = baseH
        )
        val effectiveGrade = if (flipTransform.exposureDelta != 0f) {
            grade.copy(exposure = (grade.exposure + flipTransform.exposureDelta).coerceAtLeast(-2.0f))
        } else {
            grade
        }

        computeCroppedTexMatrix(targetW = baseW, targetH = baseH)
        glRenderer.drawFrame(
            texMatrix = finalTexMatrix,
            grade = effectiveGrade,
            viewportWidth = flipTransform.viewportWidth,
            viewportHeight = flipTransform.viewportHeight,
            timeSec = elapsedSec,
            viewportX = flipTransform.viewportX,
            viewportY = flipTransform.viewportY,
            blurAmount = flipTransform.blurAmount
        )

        if (hasEverReceivedFrame && !flipAnimator.isActive) {
            snapshotDelegate.captureOptionalSnapshots(
                baseW = baseW,
                baseH = baseH,
                recordingW = recordingController.activeWidth,
                recordingH = recordingController.activeHeight,
                baseGrade = baseGrade,
                elapsedSec = elapsedSec,
                glRenderer = glRenderer
            ) { targetW, targetH ->
                computeCroppedTexMatrix(targetW = targetW, targetH = targetH)
                finalTexMatrix
            }
        }

        if (frameUpdated) {
            recordingController.renderFrameIfActive(
                sourceUprightWidth = sourceUprightWidth,
                sourceUprightHeight = sourceUprightHeight,
                stagedIsFrontFacing = stagedIsFrontFacing,
                mirrorFrontCamera = mirrorFrontCamera,
                rawTexMatrix = rawTexMatrix,
                baseGrade = baseGrade,
                elapsedSec = elapsedSec,
                glRenderer = glRenderer
            )
        }

        if (flipAnimator.isActive) {
            host.requestRender()
        }
    }

    private fun computeCroppedTexMatrix(
        targetW: Int,
        targetH: Int,
        flipU: Boolean = false,
        flipV: Boolean = false
    ) {
        val crop = AspectRatioCropMath.computeCenterCropScale(
            sourceWidth = sourceUprightWidth,
            sourceHeight = sourceUprightHeight,
            targetWidth = targetW,
            targetHeight = targetH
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
    }

    fun attachRecordingOnGlThread(
        surface: Surface,
        width: Int,
        height: Int,
        orientationHint: Int = 0
    ): Boolean = recordingController.attachOnGlThread(surface, width, height, orientationHint)

    fun detachRecordingOnGlThread() {
        recordingController.detachOnGlThread()
        snapshotDelegate.releaseGradedCapturerOnGlThread()
    }

    fun markSurfaceDetached() {
        synchronized(surfaceTextureLock) {
            lastAttachedSurfaceTexture = null
            lastAttachedWidth = 0
            lastAttachedHeight = 0
        }
    }

    fun reattachIfReady() {
        val vw = viewportWidth
        val vh = viewportHeight
        if (vw <= 0 || vh <= 0) return
        val st = synchronized(surfaceTextureLock) {
            val current = surfaceTexture ?: return@synchronized null
            if (lastAttachedSurfaceTexture === current) return@synchronized null
            lastAttachedSurfaceTexture = current
            lastAttachedWidth = vw
            lastAttachedHeight = vh
            current
        } ?: return
        host.onSurfaceAvailable(st, vw, vh)
    }

    fun captureFreezeFrameOnGlThread() {
        if (!hasEverReceivedFrame || surfaceTexture == null || viewportWidth <= 0 || viewportHeight <= 0) {
            return
        }
        val vw = viewportWidth.coerceAtLeast(1)
        val vh = viewportHeight.coerceAtLeast(1)
        val framing = framingRectRef.get()
        val fw = framing?.widthPx ?: 0
        val fh = framing?.heightPx ?: 0
        val targetW = if (fw > 0 && fh > 0) fw.coerceIn(1, vw) else vw
        val targetH = if (fw > 0 && fh > 0) fh.coerceIn(1, vh) else vh
        val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
        computeCroppedTexMatrix(targetW = targetW, targetH = targetH)
        snapshotDelegate.captureFreezeFrameOnGlThread(
            targetW = targetW,
            targetH = targetH,
            activeGrade = activeGrade,
            elapsedSec = elapsedSec,
            glRenderer = glRenderer,
            texMatrix = finalTexMatrix
        )
    }

    fun nudgeFrameDrain() {
        flipAnimator.onSessionActivated()
        if (surfaceTexture != null && viewportWidth > 0 && viewportHeight > 0) {
            host.requestRender()
        }
    }

    fun triggerFlipAnimation() {
        flipAnimator.trigger(SystemClock.elapsedRealtime())
        host.requestRender()
    }

    fun requestRawSnapshot(edgePx: Int, onCaptured: (Bitmap?) -> Unit) {
        snapshotDelegate.requestRawSnapshot(edgePx, onCaptured)
    }

    fun requestGradedSnapshot(maxEdgePx: Int, onCaptured: (Bitmap?) -> Unit) {
        snapshotDelegate.requestGradedSnapshot(maxEdgePx, onCaptured)
    }

    fun setRecordingPaused(paused: Boolean) {
        recordingController.setPaused(paused)
    }

    fun cancelPendingSnapshots() {
        snapshotDelegate.cancelPendingSnapshots()
    }

    fun applyLutOnGlThread(lutData: CubeLutData?) {
        glRenderer.setActiveLut(lutData)
    }

    fun releaseOnGlThread() {
        detachRecordingOnGlThread()
        snapshotDelegate.releaseAllOnGlThread()
        synchronized(surfaceTextureLock) {
            surfaceTexture?.setOnFrameAvailableListener(null)
            surfaceTexture?.release()
            surfaceTexture = null
            lastAttachedSurfaceTexture = null
            lastAttachedWidth = 0
            lastAttachedHeight = 0
        }
        glRenderer.release()
    }

    fun releaseSurfaceTextureIfPaused() {
        snapshotDelegate.cancelPendingSnapshots()
        synchronized(surfaceTextureLock) {
            val st = surfaceTexture
            surfaceTexture = null
            lastAttachedSurfaceTexture = null
            lastAttachedWidth = 0
            lastAttachedHeight = 0
            st?.setOnFrameAvailableListener(null)
            st?.release()
        }
    }
}
