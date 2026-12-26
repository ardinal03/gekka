package com.aex.noctis.engine.shader

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Surface
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.SliderMapper
import com.aex.noctis.engine.video.EglRecordingSurface
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Live OpenGL ES 3.2 viewfinder [GLSurfaceView] hosting [PresetGlRenderer].
 * - Deduplicates 3D LUT texture uploads so slider drags never thrash GPU texture memory.
 * - Supports zero-copy secondary [EglRecordingSurface] rendering for live-LUT MP4 video recording.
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

    fun detachRecordingSurface() {
        queueEvent { renderer.detachRecordingOnGlThread() }
    }

    fun onHostResume() {
        onResume()
        renderer.reattachIfReady()
    }

    fun onHostPause() {
        detachRecordingSurface()
        onSurfaceTextureDestroyed?.invoke()
        onPause()
    }

    override fun onDetachedFromWindow() {
        detachRecordingSurface()
        onSurfaceTextureDestroyed?.invoke()
        queueEvent { renderer.releaseOnGlThread() }
        super.onDetachedFromWindow()
    }

    private inner class ViewfinderGlRenderer : Renderer {
        private val glRenderer = PresetGlRenderer()
        private var recordingSurface: EglRecordingSurface? = null

        @Volatile
        private var surfaceTexture: SurfaceTexture? = null
        private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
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
            runCatching {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
                val ts = st.timestamp
                if (ts > 0L) timestampNs = ts
            }
            val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
            val grade = activeGrade

            // 1. Render to onscreen viewfinder
            glRenderer.drawFrame(
                texMatrix = texMatrix,
                grade = grade,
                viewportWidth = viewportWidth.coerceAtLeast(1),
                viewportHeight = viewportHeight.coerceAtLeast(1),
                timeSec = elapsedSec
            )

            // 2. Render identical GPU-graded frame to MediaRecorder surface when recording
            val rec = recordingSurface
            if (rec != null) {
                rec.renderFrameOnGlThread(timestampNs) {
                    glRenderer.drawFrame(
                        texMatrix = texMatrix,
                        grade = grade,
                        viewportWidth = rec.width,
                        viewportHeight = rec.height,
                        timeSec = elapsedSec
                    )
                }
            }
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
}
