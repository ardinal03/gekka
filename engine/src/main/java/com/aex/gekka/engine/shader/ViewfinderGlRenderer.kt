package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES30
import android.opengl.GLSurfaceView.Renderer
import android.opengl.Matrix
import android.os.SystemClock
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.engine.video.EglRecordingSurface
import timber.log.Timber
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.roundToInt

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
    private val freezeBuffer = ViewfinderFreezeBuffer()
    private val snapshotCapturer = PreviewSnapshotCapturer()
    private val gradedSnapshotCapturer = PreviewSnapshotCapturer()
    private val flipAnimator = ViewfinderFlipAnimator()
    private var recordingSurface: EglRecordingSurface? = null
    private var lastVideoPtsNs: Long = 0L
    private var recordingOrientationHint: Int = 0

    @Volatile
    var mirrorFrontCamera: Boolean = true

    @Volatile
    var onFlipSettled: (() -> Unit)? = null

    @Volatile
    private var stagedIsFrontFacing: Boolean = false

    @Volatile
    private var pendingIsFrontFacing: Boolean = false

    @Volatile
    private var isRecordingPaused: Boolean = false

    @Volatile
    private var pendingSnapshotEdgePx: Int = 144

    private val pendingSnapshotCallback = AtomicReference<((Bitmap?) -> Unit)?>(null)

    @Volatile
    private var pendingGradedSnapshotMaxEdgePx: Int = 1920

    private val pendingGradedSnapshotCallback = AtomicReference<((Bitmap?) -> Unit)?>(null)

    @Volatile
    private var surfaceTexture: SurfaceTexture? = null

    @Volatile
    private var lastAttachedSurfaceTexture: SurfaceTexture? = null

    private var lastConsumedCameraTimestampNs: Long = Long.MIN_VALUE
    private val rawTexMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val cropMatrix = FloatArray(16)
    private val finalTexMatrix = FloatArray(16)

    @Volatile
    private var sourceUprightWidth: Int = 1080

    @Volatile
    private var sourceUprightHeight: Int = 1440

    @Volatile
    private var pendingUprightWidth: Int = 1080

    @Volatile
    private var pendingUprightHeight: Int = 1440

    @Volatile
    private var hasPendingBufferSize: Boolean = false

    @Volatile
    private var hasEverReceivedFrame: Boolean = false

    @Volatile
    private var viewportWidth = 0

    @Volatile
    private var viewportHeight = 0

    @Volatile
    var frameLeftPx = 0

    @Volatile
    var frameTopPx = 0

    @Volatile
    var frameWidthPx = 0

    @Volatile
    var frameHeightPx = 0

    private val startMs = SystemClock.elapsedRealtime()

    @Volatile
    var activeGrade: ResolvedShaderGrade = SliderMapper.resolveGrade(BuiltInPresets.DEFAULT)

    @Volatile
    var powerPolicy: ViewfinderPowerPolicy = ViewfinderPowerPolicy.FULL_POWER

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        cancelPendingSnapshots()
        recordingSurface?.releaseOnGlThread()
        recordingSurface = null
        host.onRecordingSurfaceActiveChanged(false)
        isRecordingPaused = false
        freezeBuffer.onContextLost()
        snapshotCapturer.onContextLost()
        gradedSnapshotCapturer.onContextLost()
        surfaceTexture?.setOnFrameAvailableListener(null)
        surfaceTexture?.release()
        surfaceTexture = null
        lastAttachedSurfaceTexture = null

        val oesTexId = glRenderer.onGlContextCreated()
        lastConsumedCameraTimestampNs = Long.MIN_VALUE
        hasEverReceivedFrame = false
        val st = SurfaceTexture(oesTexId).apply {
            setOnFrameAvailableListener {
                host.requestRender()
            }
        }
        surfaceTexture = st
        host.consumePendingRecordingDetach()
        host.flushPendingLutUpload { /* clear pending flag; re-apply below */ }
        host.getLastUploadedLut()?.let { glRenderer.setActiveLut(it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        viewportWidth = w
        viewportHeight = h
        surfaceTexture?.let { st ->
            lastAttachedSurfaceTexture = st
            host.onSurfaceAvailable(st, w, h)
        }
    }

    fun stageCameraBufferSize(uprightW: Int, uprightH: Int, isFrontFacing: Boolean) {
        pendingUprightWidth = uprightW
        pendingUprightHeight = uprightH
        pendingIsFrontFacing = isFrontFacing
        if (!hasEverReceivedFrame) {
            sourceUprightWidth = uprightW
            sourceUprightHeight = uprightH
            stagedIsFrontFacing = isFrontFacing
            hasPendingBufferSize = false
            host.requestRender()
        } else if (uprightW != sourceUprightWidth ||
            uprightH != sourceUprightHeight ||
            isFrontFacing != stagedIsFrontFacing
        ) {
            hasPendingBufferSize = true
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (host.consumePendingRecordingDetach()) {
            detachRecordingOnGlThread()
        }
        host.flushPendingLutUpload { lutData ->
            glRenderer.setActiveLut(lutData)
        }
        val st = surfaceTexture ?: return
        var frameUpdated = false
        try {
            st.updateTexImage()
            st.getTransformMatrix(rawTexMatrix)
            val ts = st.timestamp
            if (ts != 0L && ts != lastConsumedCameraTimestampNs) {
                lastConsumedCameraTimestampNs = ts
                frameUpdated = true
                hasEverReceivedFrame = true
                if (hasPendingBufferSize) {
                    sourceUprightWidth = pendingUprightWidth
                    sourceUprightHeight = pendingUprightHeight
                    stagedIsFrontFacing = pendingIsFrontFacing
                    hasPendingBufferSize = false
                }
            }
        } catch (e: Exception) {
            Timber.d(e, "Skipped transient SurfaceTexture frame update during teardown")
        }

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

        val fw = frameWidthPx
        val fh = frameHeightPx
        val baseW: Int
        val baseH: Int
        val baseX: Int
        val baseY: Int
        if (fw > 0 && fh > 0) {
            baseW = fw.coerceIn(1, vw)
            baseH = fh.coerceIn(1, vh)
            baseX = frameLeftPx.coerceIn(0, (vw - baseW).coerceAtLeast(0))
            val clampedTop = frameTopPx.coerceIn(0, (vh - baseH).coerceAtLeast(0))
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
                freezeBuffer.blitToScreenOnGlThread(baseX, baseY, baseW, baseH)
            ) {
                return
            }
        }

        val nowMs = SystemClock.elapsedRealtime()
        if (frameUpdated && flipAnimator.onNewFrameArrived()) {
            onFlipSettled?.invoke()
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
            captureOptionalRawSnapshot(edge = pendingSnapshotEdgePx)
            captureOptionalGradedSnapshot(
                baseW = baseW,
                baseH = baseH,
                baseGrade = baseGrade,
                elapsedSec = elapsedSec
            )
        }

        val rec = recordingSurface
        if (rec != null && frameUpdated && !isRecordingPaused) {
            renderRecordingFrame(rec, baseGrade, elapsedSec)
        }

        if (flipAnimator.isActive) {
            host.requestRender()
        }
    }

    private fun captureOptionalRawSnapshot(edge: Int) {
        val snapCb = pendingSnapshotCallback.getAndSet(null) ?: return
        computeCroppedTexMatrix(targetW = edge, targetH = edge)
        val snapshot = snapshotCapturer.captureOnGlThread(edge) { w, h ->
            glRenderer.drawNeutralFrame(
                texMatrix = finalTexMatrix,
                viewportWidth = w,
                viewportHeight = h
            )
        }
        snapCb(snapshot)
    }

    private fun captureOptionalGradedSnapshot(
        baseW: Int,
        baseH: Int,
        baseGrade: ResolvedShaderGrade,
        elapsedSec: Float
    ) {
        val gradedSnapCb = pendingGradedSnapshotCallback.getAndSet(null) ?: return
        val maxEdge = pendingGradedSnapshotMaxEdgePx
        val refW = (recordingSurface?.width ?: baseW).coerceAtLeast(1)
        val refH = (recordingSurface?.height ?: baseH).coerceAtLeast(1)
        val (snapW, snapH) = if (refH >= refW) {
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
        computeCroppedTexMatrix(targetW = snapW, targetH = snapH)
        val snapshot = gradedSnapshotCapturer.captureRectOnGlThread(snapW, snapH) { w, h, fboId ->
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
                grade = baseGrade,
                viewportWidth = w,
                viewportHeight = h,
                timeSec = elapsedSec,
                restoreFboId = fboId
            )
        }
        gradedSnapCb(snapshot)
    }

    private fun renderRecordingFrame(
        rec: EglRecordingSurface,
        baseGrade: ResolvedShaderGrade,
        elapsedSec: Float
    ) {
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
        computeCroppedTexMatrix(
            targetW = rec.width,
            targetH = rec.height,
            flipU = flipU,
            flipV = flipV
        )
        rec.renderFrameOnGlThread(pts) {
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
                grade = baseGrade,
                viewportWidth = rec.width,
                viewportHeight = rec.height,
                timeSec = elapsedSec
            )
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

    fun detachRecordingOnGlThread() {
        recordingSurface?.releaseOnGlThread()
        recordingSurface = null
        lastVideoPtsNs = 0L
        isRecordingPaused = false
        gradedSnapshotCapturer.releaseOnGlThread()
    }

    fun markSurfaceDetached() {
        lastAttachedSurfaceTexture = null
    }

    fun reattachIfReady() {
        val st = surfaceTexture ?: return
        if (lastAttachedSurfaceTexture === st) return
        if (viewportWidth > 0 && viewportHeight > 0) {
            lastAttachedSurfaceTexture = st
            host.onSurfaceAvailable(st, viewportWidth, viewportHeight)
        }
    }

    fun captureFreezeFrameOnGlThread() {
        if (!hasEverReceivedFrame || surfaceTexture == null || viewportWidth <= 0 || viewportHeight <= 0) {
            return
        }
        val vw = viewportWidth.coerceAtLeast(1)
        val vh = viewportHeight.coerceAtLeast(1)
        val fw = frameWidthPx
        val fh = frameHeightPx
        val targetW = if (fw > 0 && fh > 0) fw.coerceIn(1, vw) else vw
        val targetH = if (fw > 0 && fh > 0) fh.coerceIn(1, vh) else vh
        val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
        computeCroppedTexMatrix(targetW = targetW, targetH = targetH)
        freezeBuffer.captureOnGlThread(targetW, targetH) { snapW, snapH, boundFboId ->
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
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
        pendingSnapshotEdgePx = edgePx.coerceIn(64, 256)
        pendingSnapshotCallback.getAndSet(onCaptured)?.invoke(null)
    }

    fun requestGradedSnapshot(maxEdgePx: Int, onCaptured: (Bitmap?) -> Unit) {
        pendingGradedSnapshotMaxEdgePx = maxEdgePx.coerceIn(480, 1920)
        pendingGradedSnapshotCallback.getAndSet(onCaptured)?.invoke(null)
    }

    fun setRecordingPaused(paused: Boolean) {
        isRecordingPaused = paused
    }

    fun cancelPendingSnapshots() {
        pendingSnapshotCallback.getAndSet(null)?.invoke(null)
        pendingGradedSnapshotCallback.getAndSet(null)?.invoke(null)
    }

    fun applyLutOnGlThread(lutData: CubeLutData?) {
        glRenderer.setActiveLut(lutData)
    }

    fun releaseOnGlThread() {
        cancelPendingSnapshots()
        detachRecordingOnGlThread()
        freezeBuffer.releaseOnGlThread()
        snapshotCapturer.releaseOnGlThread()
        gradedSnapshotCapturer.releaseOnGlThread()
        surfaceTexture?.setOnFrameAvailableListener(null)
        surfaceTexture?.release()
        surfaceTexture = null
        lastAttachedSurfaceTexture = null
        glRenderer.release()
    }

    fun releaseSurfaceTextureIfPaused() {
        val st = surfaceTexture
        surfaceTexture = null
        st?.setOnFrameAvailableListener(null)
        st?.release()
    }
}
