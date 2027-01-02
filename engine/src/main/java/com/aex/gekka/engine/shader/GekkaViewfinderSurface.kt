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
import com.aex.gekka.engine.video.EglRecordingSurface
import timber.log.Timber
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Live OpenGL ES 3.2 viewfinder [GLSurfaceView] hosting [PresetGlRenderer].
 * - Applies true aspect-ratio center-crop matrices (zero stretch on 19.5:9 S25U / Z Fold / 9:16 video).
 * - Feeds ONLY new camera frames with monotonic `CLOCK_MONOTONIC` PTS into [EglRecordingSurface].
 * - Delegates GL rendering and 3D flip animation to [ViewfinderGlRenderer] and [ViewfinderFlipAnimator].
 */
public class GekkaViewfinderSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    @Volatile
    private var onSurfaceTextureReady: ((SurfaceTexture, Int, Int) -> Unit)? = null

    @Volatile
    private var onSurfaceTextureDestroyed: ((permanent: Boolean) -> Unit)? = null

    @Volatile
    private var lastUploadedLut: CubeLutData? = null

    @Volatile
    private var hasUploadedInitialLut: Boolean = false

    @Volatile
    private var pendingLutUpload: Boolean = false

    @Volatile
    private var isGlThreadPaused: Boolean = false

    @Volatile
    private var hasActiveRecordingSurface: Boolean = false

    @Volatile
    private var pendingRecordingDetach: Boolean = false

    @Volatile
    private var isResumeWarmupActive: Boolean = false

    @Volatile
    private var isHostPausedState: Boolean = false

    @Volatile
    private var freshFramesSinceResume: Int = 0

    private val hostCallbacks = object : ViewfinderGlRenderer.HostCallbacks {
        override fun requestRender() = this@GekkaViewfinderSurface.requestRender()

        override fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
            onSurfaceTextureReady?.invoke(surfaceTexture, width, height)
        }

        override fun onRecordingSurfaceActiveChanged(active: Boolean) {
            hasActiveRecordingSurface = active
        }

        override fun isResumeWarmupActive(): Boolean = this@GekkaViewfinderSurface.isResumeWarmupActive

        override fun onWarmupFrameArrived() {
            if (!isHostPausedState) {
                val count = freshFramesSinceResume + 1
                freshFramesSinceResume = count
                if (count >= RESUME_WARMUP_FRAMES) {
                    isResumeWarmupActive = false
                }
            }
        }

        override fun consumePendingRecordingDetach(): Boolean {
            if (!pendingRecordingDetach) return false
            pendingRecordingDetach = false
            return true
        }

        override fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) {
            if (!pendingLutUpload) return
            pendingLutUpload = false
            apply(lastUploadedLut)
        }

        override fun getLastUploadedLut(): CubeLutData? = lastUploadedLut
    }

    private val renderer = ViewfinderGlRenderer(hostCallbacks)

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
        val w = uprightWidth.coerceAtLeast(1)
        val h = uprightHeight.coerceAtLeast(1)
        renderer.stageCameraBufferSize(w, h, isFrontFacing)
    }

    public fun updateMirrorFrontCamera(mirror: Boolean) {
        renderer.mirrorFrontCamera = mirror
    }

    public fun setOnFlipSettledListener(listener: (() -> Unit)?) {
        renderer.onFlipSettled = listener
    }

    internal fun nudgeFrameDrain() {
        if (!isGlThreadPaused) {
            renderer.nudgeFrameDrain()
        }
    }

    public fun triggerCameraFlipAnimation() {
        isResumeWarmupActive = false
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
        if (!isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun captureRawPreviewSnapshot(
        edgePx: Int = 144,
        onCaptured: (Bitmap?) -> Unit
    ) {
        if (isGlThreadPaused) {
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
        if (isGlThreadPaused) {
            onCaptured(null)
            return
        }
        renderer.requestGradedSnapshot(maxLongEdgePx, onCaptured)
        requestRender()
    }

    internal fun setRecordingPaused(paused: Boolean) {
        renderer.setRecordingPaused(paused)
    }

    public fun updateGrade(grade: ResolvedShaderGrade) {
        if (renderer.activeGrade == grade) return
        renderer.activeGrade = grade
        if (!isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun updateGradeAndLut(grade: ResolvedShaderGrade, lutData: CubeLutData?) {
        val lutChanged = !hasUploadedInitialLut || lutData !== lastUploadedLut || pendingLutUpload
        val gradeChanged = renderer.activeGrade != grade
        if (!lutChanged && !gradeChanged) return

        if (lutChanged) {
            lastUploadedLut = lutData
            hasUploadedInitialLut = true
        }
        if (isGlThreadPaused) {
            renderer.activeGrade = grade
            if (lutChanged) {
                pendingLutUpload = true
            }
            return
        }
        if (lutChanged) {
            pendingLutUpload = false
            queueEvent {
                renderer.activeGrade = grade
                renderer.applyLutOnGlThread(lutData)
                if (!isResumeWarmupActive) {
                    requestRender()
                }
            }
        } else {
            renderer.activeGrade = grade
            if (!isResumeWarmupActive) {
                requestRender()
            }
        }
    }

    public fun updatePowerPolicy(policy: ViewfinderPowerPolicy) {
        if (renderer.powerPolicy == policy) return
        renderer.powerPolicy = policy
        if (!isResumeWarmupActive) {
            requestRender()
        }
    }

    public fun updateLut(lutData: CubeLutData?) {
        if (hasUploadedInitialLut && lutData === lastUploadedLut && !pendingLutUpload) return
        lastUploadedLut = lutData
        hasUploadedInitialLut = true
        if (isGlThreadPaused) {
            pendingLutUpload = true
            return
        }
        pendingLutUpload = false
        queueEvent {
            renderer.applyLutOnGlThread(lutData)
            if (!isResumeWarmupActive) {
                requestRender()
            }
        }
    }

    internal fun attachRecordingSurfaceBlocking(
        surface: Surface,
        width: Int,
        height: Int,
        orientationHint: Int = 0
    ): Boolean {
        if (isGlThreadPaused) return false
        pendingRecordingDetach = false
        val latch = CountDownLatch(1)
        val attached = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        queueEvent {
            try {
                if (cancelled.get()) return@queueEvent
                val ok = renderer.attachRecordingOnGlThread(surface, width, height, orientationHint)
                attached.set(ok)
                hasActiveRecordingSurface = ok
            } finally {
                latch.countDown()
            }
        }
        val completed = try {
            latch.await(ATTACH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while attaching recording surface")
            Thread.currentThread().interrupt()
            false
        }
        if (!completed) {
            cancelled.set(true)
            hasActiveRecordingSurface = false
            pendingRecordingDetach = true
            if (!isGlThreadPaused) {
                queueEvent {
                    if (pendingRecordingDetach) {
                        pendingRecordingDetach = false
                        renderer.detachRecordingOnGlThread()
                    }
                }
            }
            return false
        }
        return attached.get()
    }

    internal fun detachRecordingSurfaceBlocking() {
        if (!hasActiveRecordingSurface && !pendingRecordingDetach) return
        hasActiveRecordingSurface = false
        if (isGlThreadPaused) {
            pendingRecordingDetach = true
            return
        }
        pendingRecordingDetach = false
        val latch = CountDownLatch(1)
        queueEvent {
            try {
                renderer.detachRecordingOnGlThread()
            } finally {
                latch.countDown()
            }
        }
        try {
            latch.await(DETACH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while detaching recording surface")
            Thread.currentThread().interrupt()
        }
    }

    public fun onHostStart() {
        if (isGlThreadPaused) {
            isGlThreadPaused = false
            onResume()
        }
        flushPendingGlUpdatesIfResumed()
    }

    public fun onHostResume() {
        keepScreenOn = true
        isHostPausedState = false
        freshFramesSinceResume = 0
        if (isGlThreadPaused) {
            isGlThreadPaused = false
            onResume()
        }
        flushPendingGlUpdatesIfResumed()
        queueEvent {
            renderer.reattachIfReady()
        }
        requestRender()
    }

    private fun flushPendingGlUpdatesIfResumed() {
        if (isGlThreadPaused) return
        val needsDetach = pendingRecordingDetach
        val needsLut = pendingLutUpload
        if (!needsDetach && !needsLut) return
        queueEvent {
            if (pendingRecordingDetach) {
                pendingRecordingDetach = false
                renderer.detachRecordingOnGlThread()
            }
            if (pendingLutUpload) {
                pendingLutUpload = false
                renderer.applyLutOnGlThread(lastUploadedLut)
                if (!isResumeWarmupActive) {
                    requestRender()
                }
            }
        }
    }

    public fun onHostPause() {
        if (!isHostPausedState) {
            isHostPausedState = true
            isResumeWarmupActive = true
            freshFramesSinceResume = 0
            captureFreezeFrameBlocking()
        }
        renderer.markSurfaceDetached()
        renderer.cancelPendingSnapshots()
        keepScreenOn = false
        detachRecordingSurfaceBlocking()
        onSurfaceTextureDestroyed?.invoke(false)
    }

    public fun onHostStop() {
        if (!isHostPausedState) {
            isHostPausedState = true
            isResumeWarmupActive = true
            freshFramesSinceResume = 0
            captureFreezeFrameBlocking()
        }
        renderer.markSurfaceDetached()
        renderer.cancelPendingSnapshots()
        keepScreenOn = false
        detachRecordingSurfaceBlocking()
        onSurfaceTextureDestroyed?.invoke(false)
        if (!isGlThreadPaused) {
            isGlThreadPaused = true
            onPause()
        }
    }

    private fun captureFreezeFrameBlocking() {
        if (isGlThreadPaused) return
        val latch = CountDownLatch(1)
        queueEvent {
            try {
                renderer.captureFreezeFrameOnGlThread()
            } finally {
                latch.countDown()
            }
        }
        try {
            latch.await(FREEZE_CAPTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while capturing viewfinder freeze frame")
            Thread.currentThread().interrupt()
        }
    }

    override fun onDetachedFromWindow() {
        keepScreenOn = false
        detachRecordingSurfaceBlocking()
        onSurfaceTextureDestroyed?.invoke(true)
        if (!isGlThreadPaused) {
            val latch = CountDownLatch(1)
            queueEvent {
                try {
                    renderer.releaseOnGlThread()
                } finally {
                    latch.countDown()
                }
            }
            val released = try {
                latch.await(RELEASE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Timber.d(e, "Interrupted while releasing GL surface")
                Thread.currentThread().interrupt()
                false
            }
            if (!released) {
                renderer.releaseSurfaceTextureIfPaused()
            }
        } else {
            renderer.releaseSurfaceTextureIfPaused()
        }
        isGlThreadPaused = true
        super.onDetachedFromWindow()
    }

    private companion object {
        const val ATTACH_TIMEOUT_MS = 600L
        const val DETACH_TIMEOUT_MS = 400L
        const val RELEASE_TIMEOUT_MS = 200L
        const val FREEZE_CAPTURE_TIMEOUT_MS = 80L
        const val RESUME_WARMUP_FRAMES = 3
    }
}
