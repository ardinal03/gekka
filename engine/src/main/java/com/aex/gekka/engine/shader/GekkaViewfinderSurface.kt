package com.aex.gekka.engine.shader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.Surface
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Full-screen OpenGL ES 3.2 viewfinder [GLSurfaceView] for Gekka:
 * - Preserves EGLContext across `onPause`/`onResume` (no shader recompilation stutter).
 * - Runs `RENDERMODE_WHEN_DIRTY` (1:1 camera frame pacing; 120Hz bursts during 3D flip).
 * - Applies true aspect-ratio center-crop matrices and feeds [com.aex.gekka.engine.video.EglRecordingSurface].
 */
public class GekkaViewfinderSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    @Volatile
    private var onSurfaceTextureReady: ((SurfaceTexture, Int, Int) -> Unit)? = null

    @Volatile
    private var onSurfaceTextureDestroyed: ((permanent: Boolean) -> Unit)? = null

    private val hostCallbacks: ViewfinderGlRenderer.HostCallbacks =
        object : ViewfinderGlRenderer.HostCallbacks {
            override fun requestRender() = this@GekkaViewfinderSurface.requestRender()

            override fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                onSurfaceTextureReady?.invoke(surfaceTexture, width, height)
            }

            override fun onRecordingSurfaceActiveChanged(active: Boolean) {
                lifecycleHelper.hasActiveRecordingSurface = active
            }

            override fun isResumeWarmupActive(): Boolean = lifecycleHelper.isWarmupHolding()

            override fun onWarmupFrameArrived() = lifecycleHelper.onWarmupFrameArrived()

            override fun consumePendingRecordingDetach(): Boolean =
                lifecycleHelper.consumePendingRecordingDetach()

            override fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) =
                lifecycleHelper.flushPendingLutUpload(apply)

            override fun getLastUploadedLut(): CubeLutData? = lifecycleHelper.lastUploadedLut
        }

    private val renderer: ViewfinderGlRenderer = ViewfinderGlRenderer(hostCallbacks)

    private val lifecycleHelper: ViewfinderSurfaceLifecycleHelper = ViewfinderSurfaceLifecycleHelper(
        renderer = renderer,
        queueEvent = { runnable -> queueEvent(runnable) },
        requestRender = { requestRender() },
        resumeGl = { onResume() },
        pauseGl = { onPause() },
        setKeepScreenOn = { on -> keepScreenOn = on },
        onNotifySurfaceDestroyed = { permanent -> onSurfaceTextureDestroyed?.invoke(permanent) }
    )

    init {
        keepScreenOn = false
        setEGLContextClientVersion(3)
        setEGLConfigChooser(RecordableEglConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    internal fun setSurfaceCallbacks(
        onReady: (SurfaceTexture, Int, Int) -> Unit,
        onDestroyed: (permanent: Boolean) -> Unit
    ) {
        onSurfaceTextureReady = onReady
        onSurfaceTextureDestroyed = onDestroyed
    }

    internal fun updateCameraBufferSize(uprightWidth: Int, uprightHeight: Int, isFrontFacing: Boolean = false) {
        renderer.stageCameraBufferSize(
            uprightW = uprightWidth.coerceAtLeast(1),
            uprightH = uprightHeight.coerceAtLeast(1),
            isFrontFacing = isFrontFacing
        )
    }

    public fun updateMirrorFrontCamera(mirror: Boolean) {
        renderer.mirrorFrontCamera = mirror
    }

    public fun setOnFlipSettledListener(listener: (() -> Unit)?) {
        renderer.onFlipSettled = listener
    }

    internal fun nudgeFrameDrain() {
        if (!lifecycleHelper.isGlThreadPaused) {
            renderer.nudgeFrameDrain()
        }
    }

    public fun triggerCameraFlipAnimation() {
        lifecycleHelper.isResumeWarmupActive = false
        renderer.triggerFlipAnimation()
        requestRender()
    }

    public fun updateFramingRect(leftPx: Int, topPx: Int, widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        if (renderer.frameLeftPx == leftPx &&
            renderer.frameTopPx == topPx &&
            renderer.frameWidthPx == widthPx &&
            renderer.frameHeightPx == heightPx
        ) {
            return
        }
        renderer.frameLeftPx = leftPx
        renderer.frameTopPx = topPx
        renderer.frameWidthPx = widthPx
        renderer.frameHeightPx = heightPx
        if (!lifecycleHelper.isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun captureRawPreviewSnapshot(
        edgePx: Int = 144,
        onCaptured: (Bitmap?) -> Unit
    ) {
        if (lifecycleHelper.isGlThreadPaused) {
            onCaptured(null)
            return
        }
        renderer.requestRawSnapshot(edgePx, onCaptured)
        requestRender()
    }

    public fun captureGradedVideoSnapshot(
        maxLongEdgePx: Int = 1920,
        onCaptured: (Bitmap?) -> Unit
    ) {
        if (lifecycleHelper.isGlThreadPaused) {
            onCaptured(null)
            return
        }
        renderer.requestGradedSnapshot(maxLongEdgePx, onCaptured)
        requestRender()
    }

    internal fun setRecordingPaused(paused: Boolean) {
        lifecycleHelper.setRecordingPausedBlocking(paused)
    }

    public fun updateGrade(grade: ResolvedShaderGrade) {
        if (renderer.activeGrade == grade) return
        renderer.activeGrade = grade
        if (!lifecycleHelper.isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun updateGradeAndLut(grade: ResolvedShaderGrade, lutData: CubeLutData?) {
        lifecycleHelper.updateGradeAndLut(grade, lutData)
    }

    public fun updatePowerPolicy(policy: ViewfinderPowerPolicy) {
        if (renderer.powerPolicy == policy) return
        renderer.powerPolicy = policy
        if (!lifecycleHelper.isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun updateLut(lutData: CubeLutData?) {
        lifecycleHelper.updateLut(lutData)
    }

    internal fun attachRecordingSurfaceBlocking(
        surface: Surface,
        width: Int,
        height: Int,
        orientationHint: Int = 0
    ): Boolean = lifecycleHelper.attachRecordingSurfaceBlocking(surface, width, height, orientationHint)

    internal fun detachRecordingSurfaceBlocking() {
        lifecycleHelper.detachRecordingSurfaceBlocking()
    }

    public fun onHostStart() {
        lifecycleHelper.onHostStart()
    }

    public fun onHostResume() {
        lifecycleHelper.onHostResume()
    }

    public fun onHostPause() {
        lifecycleHelper.onHostPause()
    }

    public fun onHostStop() {
        lifecycleHelper.onHostStop()
    }

    override fun onDetachedFromWindow() {
        lifecycleHelper.onDetachedFromWindow()
        super.onDetachedFromWindow()
    }
}
