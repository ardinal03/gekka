package com.aex.gekka.engine.shader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.engine.video.EglRecordingSurface
import timber.log.Timber
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/**
 * Live OpenGL ES 3.2 viewfinder [GLSurfaceView] hosting [PresetGlRenderer].
 * - Keeps screen awake while visible (`keepScreenOn = true`).
 * - Applies true aspect-ratio center-crop matrices (zero stretch on 19.5:9 S25U / Z Fold / 9:16 video).
 * - Feeds ONLY new camera frames with monotonic `CLOCK_MONOTONIC` PTS into [EglRecordingSurface]
 *   (zero duplicate PTS on slider tweaks and zero CLOCK_BOOTTIME/CLOCK_MONOTONIC A/V desync).
 * - Handles EGL context loss cleanly without deleting live textures or stalling paused GL threads.
 */
class GekkaViewfinderSurface @JvmOverloads constructor(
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

    private val renderer = ViewfinderGlRenderer()

    init {
        keepScreenOn = false
        setEGLContextClientVersion(3)
        setEGLConfigChooser(RecordableEglConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        // Frame-synced rendering: wakes strictly when a real Camera2 frame arrives (1:1 pacing,
        // zero wasted 120Hz duplicate QHD+ shader passes, cooler GPU, zero RenderThread contention).
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setSurfaceCallbacks(
        onReady: (SurfaceTexture, Int, Int) -> Unit,
        onDestroyed: (permanent: Boolean) -> Unit
    ) {
        onSurfaceTextureReady = onReady
        onSurfaceTextureDestroyed = onDestroyed
    }

    fun updateCameraBufferSize(uprightWidth: Int, uprightHeight: Int, isFrontFacing: Boolean = false) {
        val w = uprightWidth.coerceAtLeast(1)
        val h = uprightHeight.coerceAtLeast(1)
        renderer.stageCameraBufferSize(w, h, isFrontFacing)
    }

    fun updateMirrorFrontCamera(mirror: Boolean) {
        renderer.mirrorFrontCamera = mirror
    }

    fun setOnFlipSettledListener(listener: (() -> Unit)?) {
        renderer.onFlipSettled = listener
    }

    /**
     * Nudges the GL thread to drain any pending SurfaceTexture frame immediately after a Camera2
     * session or Camera2 Extension handoff so `RENDERMODE_WHEN_DIRTY` never stalls on an edge.
     */
    fun nudgeFrameDrain() {
        if (!isGlThreadPaused) {
            renderer.nudgeFrameDrain()
        }
    }

    /**
     * Triggers a silky 120fps GPU-native 3D horizontal flip transition on the active viewfinder
     * sub-viewport when switching between Back and Front cameras.
     */
    fun triggerCameraFlipAnimation() {
        isResumeWarmupActive = false
        renderer.triggerFlipAnimation()
        requestRender()
    }

    /**
     * Updates the GPU optical framing sub-viewport inside the fixed full-screen GLSurfaceView.
     * Eliminates Android SurfaceView/SurfaceFlinger async resize stretching ("gepeng") during
     * smooth 3:4 <-> 1:1 <-> 9:16 <-> Full <-> Video transitions.
     */
    fun updateFramingRect(leftPx: Int, topPx: Int, widthPx: Int, heightPx: Int) {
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

    /**
     * Captures a single lightweight (`~144×144`) raw ungraded square snapshot of the active OES
     * camera frame on the GL thread for `LookDrawer` visual preset card thumbnails.
     */
    fun captureRawPreviewSnapshot(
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

    /**
     * Captures a high-resolution live-LUT graded snapshot of the active OES camera frame on the
     * GL thread without interrupting Camera2 or an active MediaRecorder session.
     */
    fun captureGradedVideoSnapshot(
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

    fun setRecordingPaused(paused: Boolean) {
        renderer.setRecordingPaused(paused)
    }

    fun updateGrade(grade: ResolvedShaderGrade) {
        if (renderer.activeGrade == grade) return
        renderer.activeGrade = grade
        if (!isResumeWarmupActive) {
            requestRender()
        }
    }

    /**
     * Atomically applies both [ResolvedShaderGrade] and its matching 3D [CubeLutData] inside a
     * single GL-thread event so switching presets never renders a 1-frame `newGrade + oldLut`
     * color blink.
     */
    fun updateGradeAndLut(grade: ResolvedShaderGrade, lutData: CubeLutData?) {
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

    fun updatePowerPolicy(policy: ViewfinderPowerPolicy) {
        if (renderer.powerPolicy == policy) return
        renderer.powerPolicy = policy
        if (!isResumeWarmupActive) {
            requestRender()
        }
    }

    fun updateLut(lutData: CubeLutData?) {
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

    fun attachRecordingSurfaceBlocking(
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

    fun detachRecordingSurfaceBlocking() {
        if (!hasActiveRecordingSurface && !pendingRecordingDetach) return
        hasActiveRecordingSurface = false
        if (isGlThreadPaused) {
            // Defer EGLSurface teardown until GLThread resumes so preserveEGLContextOnPause
            // never renders onto a destroyed MediaRecorder surface.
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

    fun onHostStart() {
        if (isGlThreadPaused) {
            isGlThreadPaused = false
            onResume()
        }
        flushPendingGlUpdatesIfResumed()
    }

    fun onHostResume() {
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

    /**
     * Captures a `<0.3ms` GPU-to-GPU FBO snapshot of the last live viewfinder frame BEFORE closing
     * Camera2 on `ON_PAUSE`, keeping `GLSurfaceView`'s `EGLSurface` alive. Across translucent
     * `GalleryActivity` collapse, `surfaceRedrawNeeded()`, and the first 3 Camera2 ISP cold-open
     * warmup frames on resume, `onDrawFrame()` blits the frozen snapshot so zero black frames can
     * ever reach the display.
     */
    fun onHostPause() {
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

    fun onHostStop() {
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

    private inner class ViewfinderGlRenderer : Renderer {
        private val glRenderer = PresetGlRenderer()
        private val freezeBuffer = ViewfinderFreezeBuffer()
        private val snapshotCapturer = PreviewSnapshotCapturer()
        private val gradedSnapshotCapturer = PreviewSnapshotCapturer()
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
        @Volatile
        private var flipAnimStartMs: Long = 0L
        @Volatile
        private var flipSessionActivated: Boolean = false
        @Volatile
        private var flipNewFrameArrived: Boolean = false
        @Volatile
        private var blurRevealStartMs: Long = 0L
        private val startMs = SystemClock.elapsedRealtime()

        @Volatile
        var activeGrade: ResolvedShaderGrade = SliderMapper.resolveGrade(BuiltInPresets.DEFAULT)
        @Volatile
        var powerPolicy: ViewfinderPowerPolicy = ViewfinderPowerPolicy.FULL_POWER

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            // Release any prior SurfaceTexture / dead recording surface after EGL context recreation
            cancelPendingSnapshots()
            recordingSurface?.releaseOnGlThread()
            recordingSurface = null
            hasActiveRecordingSurface = false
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
                    requestRender()
                }
            }
            surfaceTexture = st
            pendingLutUpload = false
            pendingRecordingDetach = false
            lastUploadedLut?.let { glRenderer.setActiveLut(it) }
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            viewportWidth = w
            viewportHeight = h
            surfaceTexture?.let { st ->
                lastAttachedSurfaceTexture = st
                onSurfaceTextureReady?.invoke(st, w, h)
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
                requestRender()
            } else if (uprightW != sourceUprightWidth ||
                uprightH != sourceUprightHeight ||
                isFrontFacing != stagedIsFrontFacing
            ) {
                // Stage until st.updateTexImage() consumes the newly configured session's first frame
                // so the previous buffer is NEVER drawn with the next session's aspect/facing matrix.
                hasPendingBufferSize = true
            }
        }

        override fun onDrawFrame(gl: GL10?) {
            if (pendingRecordingDetach) {
                pendingRecordingDetach = false
                detachRecordingOnGlThread()
            }
            if (pendingLutUpload) {
                pendingLutUpload = false
                glRenderer.setActiveLut(lastUploadedLut)
            }
            val st = surfaceTexture ?: return
            var frameUpdated = false
            try {
                // Always call updateTexImage() on every VSync to immediately release previous
                // BufferQueue slots back to Camera2 / Samsung BokehExt (prevents -110 ETIMEDOUT).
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

            // Always draw a full frame inside onDrawFrame() before GLSurfaceView swaps buffers
            // (never early-return here or eglSwapBuffers will strobe stale/black backbuffers).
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

            // Clear full SurfaceView to pure AMOLED black outside the active framing viewport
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
                // Convert Android top-origin Y into OpenGL bottom-origin Y
                baseY = (vh - (clampedTop + baseH)).coerceAtLeast(0)
            } else {
                baseW = vw
                baseH = vh
                baseX = 0
                baseY = 0
            }

            // Hold GPU freeze-frame snapshot across ON_PAUSE, surfaceRedrawNeeded(), and the first
            // 3 cold-open Camera2 ISP warmup frames (~50ms at 60fps) so zero black frames ever blink.
            if (isResumeWarmupActive) {
                if (!isHostPausedState && frameUpdated) {
                    val count = freshFramesSinceResume + 1
                    freshFramesSinceResume = count
                    if (count >= RESUME_WARMUP_FRAMES) {
                        isResumeWarmupActive = false
                    }
                }
                if (isResumeWarmupActive &&
                    freezeBuffer.blitToScreenOnGlThread(baseX, baseY, baseW, baseH)
                ) {
                    return
                }
            }

            // Synchronized 2-Phase Vertical 3D Flip + GPU Frosted Blur Reveal:
            // 1. Folds & unfolds vertically (480ms) while ramping into a creamy frosted blur.
            // 2. Holds frosted blur throughout Camera2 sensor/extension handoff (zero frozen-frame feel).
            // 3. Smoothly pulls focus from frosted blur -> crystal sharp (260ms) once the NEW lens
            //    delivers its first real frame (with a 1300ms safety watchdog).
            val nowMs = SystemClock.elapsedRealtime()
            val flipStart = flipAnimStartMs
            var drawW = baseW
            var drawH = baseH
            var drawX = baseX
            var drawY = baseY
            var effectiveGrade = grade
            var blurAmount = 0f

            if (flipStart > 0L) {
                val elapsedFlip = (nowMs - flipStart).coerceAtLeast(0L)
                if (frameUpdated && flipSessionActivated && !flipNewFrameArrived) {
                    flipNewFrameArrived = true
                    onFlipSettled?.invoke()
                }

                // Phase 1: Vertical 3D card-flip fold (0 -> 480ms)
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
                    effectiveGrade = grade.copy(
                        exposure = (grade.exposure - foldDepth * 0.72f).coerceAtLeast(-2.0f)
                    )
                }

                // Trigger smooth focus-pull reveal once the new camera's first frame arrives past 90°
                // (or automatically after safety timeout so blur can never get stuck)
                if (blurRevealStartMs == 0L) {
                    val readyToReveal = (flipNewFrameArrived && elapsedFlip >= FLIP_ANIM_DURATION_MS / 2L) ||
                        elapsedFlip >= FLIP_MAX_BLUR_HOLD_MS
                    if (readyToReveal) {
                        blurRevealStartMs = nowMs
                    }
                }

                // Compute smooth frosted blur envelope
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
                            flipAnimStartMs = 0L
                            flipSessionActivated = false
                            flipNewFrameArrived = false
                            blurRevealStartMs = 0L
                        }
                    }
                }
            }

            // 1. Center-cropped onscreen viewfinder locked atomically to the base framing ratio
            computeCroppedTexMatrix(targetW = baseW, targetH = baseH)
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
                grade = effectiveGrade,
                viewportWidth = drawW,
                viewportHeight = drawH,
                timeSec = elapsedSec,
                viewportX = drawX,
                viewportY = drawY,
                blurAmount = blurAmount
            )

            // 1b. Optional 1-shot raw ungraded square snapshot for LookDrawer preset cards
            if (hasEverReceivedFrame && flipAnimStartMs == 0L) {
                val snapCb = pendingSnapshotCallback.getAndSet(null)
                if (snapCb != null) {
                    val edge = pendingSnapshotEdgePx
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
            }

            // 1c. Optional 1-shot graded live-LUT snapshot taken while recording video
            if (hasEverReceivedFrame && flipAnimStartMs == 0L) {
                val gradedSnapCb = pendingGradedSnapshotCallback.getAndSet(null)
                if (gradedSnapCb != null) {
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
            }

            // 2. Feed MediaRecorder ONLY when a real new camera frame arrived and not paused,
            // using monotonic CLOCK_MONOTONIC timestamps aligned with AudioRecord
            val rec = recordingSurface
            if (rec != null && frameUpdated && !isRecordingPaused) {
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

            // Keep 120Hz animation frames flowing strictly while the 3D camera flip / blur reveal is active
            if (flipAnimStartMs > 0L) {
                requestRender()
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
            // Hold paused until MediaRecorder.start() succeeds so zero pre-start frames stall the queue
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
                onSurfaceTextureReady?.invoke(st, viewportWidth, viewportHeight)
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
            if (flipAnimStartMs > 0L) {
                flipSessionActivated = true
            }
            // Always request one render so edge-triggered SurfaceTexture drains any queued pre-pause
            // buffer even during resume warmup (freezeBuffer still hides warmup frames with 0 blink).
            if (surfaceTexture != null &&
                viewportWidth > 0 &&
                viewportHeight > 0
            ) {
                requestRender()
            }
        }

        fun triggerFlipAnimation() {
            flipAnimStartMs = SystemClock.elapsedRealtime()
            flipSessionActivated = false
            flipNewFrameArrived = false
            blurRevealStartMs = 0L
            requestRender()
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

    companion object {
        private const val ATTACH_TIMEOUT_MS = 600L
        private const val DETACH_TIMEOUT_MS = 400L
        private const val RELEASE_TIMEOUT_MS = 200L
        private const val FREEZE_CAPTURE_TIMEOUT_MS = 80L
        private const val RESUME_WARMUP_FRAMES = 3
        private const val FLIP_ANIM_DURATION_MS = 480L
        private const val FLIP_BLUR_IN_MS = 160L
        private const val FLIP_BLUR_OUT_MS = 260L
        private const val FLIP_MAX_BLUR_HOLD_MS = 1_300L
        private const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        private const val EGL_OPENGL_ES2_BIT = 0x0004
        private const val EGL_RECORDABLE_ANDROID = 0x3142
    }

    private class RecordableEglConfigChooser : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val candidates = listOf(
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                    EGL_RECORDABLE_ANDROID, 1,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                    EGL_RECORDABLE_ANDROID, 1,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_NONE
                )
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            for (spec in candidates) {
                if (egl.eglChooseConfig(display, spec, configs, 1, numConfigs) && numConfigs[0] > 0) {
                    val chosen = configs[0]
                    if (chosen != null) return chosen
                }
            }
            error("Unable to select a compatible RGBA8 EGLConfig for Gekka viewfinder.")
        }
    }
}
