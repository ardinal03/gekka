package com.aex.noctis.engine.shader

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Surface
import com.aex.noctis.domain.camera.AspectRatioCropMath
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.SliderMapper
import com.aex.noctis.engine.video.EglRecordingSurface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/**
 * Live OpenGL ES 3.2 viewfinder [GLSurfaceView] hosting [PresetGlRenderer].
 * - Applies true aspect-ratio center-crop matrices so 4:3/16:9 camera buffers never stretch on
 *   19.5:9 S25 Ultra screens, square Z Fold displays, or 9:16 4K video recordings.
 * - Deduplicates 3D LUT texture uploads and uses a bounded latch when detaching recording surfaces.
 */
class NoctisViewfinderSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private var onSurfaceTextureReady: ((SurfaceTexture, Int, Int) -> Unit)? = null
    private var onSurfaceTextureDestroyed: (() -> Unit)? = null
    private var lastUploadedLut: CubeLutData? = null
    private var hasUploadedInitialLut: Boolean = false
    private val renderer = ViewfinderGlRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(RecordableEglConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setSurfaceCallbacks(
        onReady: (SurfaceTexture, Int, Int) -> Unit,
        onDestroyed: () -> Unit
    ) {
        onSurfaceTextureReady = onReady
        onSurfaceTextureDestroyed = onDestroyed
    }

    fun updateCameraBufferSize(uprightWidth: Int, uprightHeight: Int) {
        renderer.sourceUprightWidth = uprightWidth.coerceAtLeast(1)
        renderer.sourceUprightHeight = uprightHeight.coerceAtLeast(1)
        requestRender()
    }

    fun updateGrade(grade: ResolvedShaderGrade) {
        renderer.activeGrade = grade
        requestRender()
    }

    fun updateLut(lutData: CubeLutData?) {
        if (hasUploadedInitialLut && lutData === lastUploadedLut) return
        lastUploadedLut = lutData
        hasUploadedInitialLut = true
        queueEvent {
            renderer.applyLutOnGlThread(lutData)
            requestRender()
        }
    }

    fun attachRecordingSurface(surface: Surface, width: Int, height: Int) {
        queueEvent { renderer.attachRecordingOnGlThread(surface, width, height) }
    }

    fun detachRecordingSurfaceBlocking() {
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
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    fun onHostResume() {
        onResume()
        renderer.reattachIfReady()
    }

    fun onHostPause() {
        detachRecordingSurfaceBlocking()
        onSurfaceTextureDestroyed?.invoke()
        onPause()
    }

    override fun onDetachedFromWindow() {
        detachRecordingSurfaceBlocking()
        onSurfaceTextureDestroyed?.invoke()
        queueEvent { renderer.releaseOnGlThread() }
        super.onDetachedFromWindow()
    }

    private inner class ViewfinderGlRenderer : Renderer {
        private val glRenderer = PresetGlRenderer()
        private var recordingSurface: EglRecordingSurface? = null

        @Volatile
        private var surfaceTexture: SurfaceTexture? = null
        private val rawTexMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
        private val cropMatrix = FloatArray(16)
        private val finalTexMatrix = FloatArray(16)

        @Volatile
        var sourceUprightWidth: Int = 1080
        @Volatile
        var sourceUprightHeight: Int = 1440
        @Volatile
        private var viewportWidth = 0
        @Volatile
        private var viewportHeight = 0
        private val startMs = SystemClock.elapsedRealtime()

        @Volatile
        var activeGrade: ResolvedShaderGrade = SliderMapper.resolveGrade(BuiltInPresets.LEICA_NATURAL)

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val oesTexId = glRenderer.onGlContextCreated()
            val st = SurfaceTexture(oesTexId).apply {
                setOnFrameAvailableListener { requestRender() }
            }
            surfaceTexture = st
            lastUploadedLut?.let { glRenderer.setActiveLut(it) }
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            viewportWidth = w
            viewportHeight = h
            surfaceTexture?.let { st ->
                onSurfaceTextureReady?.invoke(st, w, h)
            }
        }

        override fun onDrawFrame(gl: GL10?) {
            val st = surfaceTexture ?: return
            var timestampNs = System.nanoTime()
            try {
                st.updateTexImage()
                st.getTransformMatrix(rawTexMatrix)
                val ts = st.timestamp
                if (ts > 0L) timestampNs = ts
            } catch (_: Exception) {
                // Skip transient SurfaceTexture frame update error during surface teardown
            }
            val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
            val grade = activeGrade
            val vw = viewportWidth.coerceAtLeast(1)
            val vh = viewportHeight.coerceAtLeast(1)

            // 1. Center-cropped onscreen viewfinder (zero stretch on 19.5:9 S25U / Z Fold)
            computeCroppedTexMatrix(targetW = vw, targetH = vh)
            glRenderer.drawFrame(
                texMatrix = finalTexMatrix,
                grade = grade,
                viewportWidth = vw,
                viewportHeight = vh,
                timeSec = elapsedSec
            )

            // 2. Center-cropped 9:16 MediaRecorder frame when recording
            val rec = recordingSurface
            if (rec != null) {
                computeCroppedTexMatrix(targetW = rec.width, targetH = rec.height)
                rec.renderFrameOnGlThread(timestampNs) {
                    glRenderer.drawFrame(
                        texMatrix = finalTexMatrix,
                        grade = grade,
                        viewportWidth = rec.width,
                        viewportHeight = rec.height,
                        timeSec = elapsedSec
                    )
                }
            }
        }

        private fun computeCroppedTexMatrix(targetW: Int, targetH: Int) {
            val crop = AspectRatioCropMath.computeCenterCropScale(
                sourceWidth = sourceUprightWidth,
                sourceHeight = sourceUprightHeight,
                targetWidth = targetW,
                targetHeight = targetH
            )
            Matrix.setIdentityM(cropMatrix, 0)
            Matrix.translateM(cropMatrix, 0, 0.5f, 0.5f, 0f)
            Matrix.scaleM(cropMatrix, 0, crop.scaleU, crop.scaleV, 1f)
            Matrix.translateM(cropMatrix, 0, -0.5f, -0.5f, 0f)
            Matrix.multiplyMM(finalTexMatrix, 0, rawTexMatrix, 0, cropMatrix, 0)
        }

        fun attachRecordingOnGlThread(surface: Surface, width: Int, height: Int) {
            recordingSurface?.releaseOnGlThread()
            val next = EglRecordingSurface(surface, width, height)
            recordingSurface = if (next.initOnGlThread()) next else null
        }

        fun detachRecordingOnGlThread() {
            recordingSurface?.releaseOnGlThread()
            recordingSurface = null
        }

        fun reattachIfReady() {
            val st = surfaceTexture ?: return
            if (viewportWidth > 0 && viewportHeight > 0) {
                onSurfaceTextureReady?.invoke(st, viewportWidth, viewportHeight)
            }
        }

        fun applyLutOnGlThread(lutData: CubeLutData?) {
            glRenderer.setActiveLut(lutData)
        }

        fun releaseOnGlThread() {
            detachRecordingOnGlThread()
            surfaceTexture?.setOnFrameAvailableListener(null)
            surfaceTexture?.release()
            surfaceTexture = null
            glRenderer.release()
        }
    }

    companion object {
        private const val DETACH_TIMEOUT_MS = 400L
        private const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        private const val EGL_OPENGL_ES2_BIT = 0x0004
        private const val EGL_RECORDABLE_ANDROID = 0x3142
    }

    /**
     * Chooses an RGBA8 EGLConfig with [EGL_RECORDABLE_ANDROID] enabled so the live viewfinder
     * context can directly render into a [MediaRecorder] input surface without EGL_BAD_MATCH.
     */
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
                if (egl.eglChooseConfig(display, spec, configs, 1, numConfigs) &&
                    numConfigs[0] > 0 && configs[0] != null
                ) {
                    return configs[0]!!
                }
            }
            error("Unable to select a compatible RGBA8 EGLConfig for Noctis viewfinder.")
        }
    }
}
