package com.aex.noctis.engine.shader

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.AttributeSet
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.SliderMapper
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Live OpenGL ES 3.2 viewfinder [GLSurfaceView] hosting [PresetGlRenderer].
 * Streams Camera2 OES frames directly through Noctis's single-source color grading shader at 60fps.
 */
class NoctisViewfinderSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private var onSurfaceTextureReady: ((SurfaceTexture, Int, Int) -> Unit)? = null
    private var onSurfaceTextureDestroyed: (() -> Unit)? = null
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
        queueEvent {
            renderer.applyLutOnGlThread(lutData)
            requestRender()
        }
    }

    override fun onDetachedFromWindow() {
        onSurfaceTextureDestroyed?.invoke()
        queueEvent { renderer.releaseOnGlThread() }
        super.onDetachedFromWindow()
    }

    private inner class ViewfinderGlRenderer : Renderer {
        private val glRenderer = PresetGlRenderer()
        private var surfaceTexture: SurfaceTexture? = null
        private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
        private var viewportWidth = 1
        private var viewportHeight = 1
        private val startMs = SystemClock.elapsedRealtime()

        @Volatile
        var activeGrade: ResolvedShaderGrade = SliderMapper.resolveGrade(BuiltInPresets.LEICA_NATURAL)

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val oesTexId = glRenderer.onGlContextCreated()
            val st = SurfaceTexture(oesTexId).apply {
                setOnFrameAvailableListener { requestRender() }
            }
            surfaceTexture = st
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewportWidth = width.coerceAtLeast(1)
            viewportHeight = height.coerceAtLeast(1)
            surfaceTexture?.let { st ->
                onSurfaceTextureReady?.invoke(st, viewportWidth, viewportHeight)
            }
        }

        override fun onDrawFrame(gl: GL10?) {
            val st = surfaceTexture ?: return
            runCatching {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
            }
            val elapsedSec = (SystemClock.elapsedRealtime() - startMs) / 1000f
            glRenderer.drawFrame(
                texMatrix = texMatrix,
                grade = activeGrade,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                timeSec = elapsedSec
            )
        }

        fun applyLutOnGlThread(lutData: CubeLutData?) {
            glRenderer.setActiveLut(lutData)
        }

        fun releaseOnGlThread() {
            surfaceTexture?.setOnFrameAvailableListener(null)
            surfaceTexture?.release()
            surfaceTexture = null
            glRenderer.release()
        }
    }
}
