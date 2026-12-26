package com.aex.noctis.engine.shader

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import androidx.core.graphics.createBitmap
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.CubeLutData
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Headless EGL14 offscreen OpenGL ES 3.2 processor for still photos and Gallery Re-Preset Editor.
 * Executes the exact same [NoctisShaderProgram] math as the live viewfinder with strict EGL/GL validation.
 */
class OffscreenBitmapProcessor {

    private val renderLock = Any()

    fun render(
        source: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData? = null
    ): Bitmap = synchronized(renderLock) {
        require(!source.isRecycled) { "Cannot grade a recycled source bitmap." }
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "EGL display is unavailable." }

        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) {
            "Failed to initialize EGL14 display."
        }

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        val program = NoctisShaderProgram(isExternalOes = false)
        var srcTexId = 0
        var lutTexId = 0

        try {
            val config = chooseEglConfig(display, EGLExt.EGL_OPENGL_ES3_BIT_KHR)
                ?: chooseEglConfig(display, EGL14.EGL_OPENGL_ES2_BIT)
                ?: error("No compatible EGLConfig found for offscreen ES3 rendering.")

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(context != EGL14.EGL_NO_CONTEXT) {
                "Failed to create OpenGL ES 3 EGLContext (err=0x${EGL14.eglGetError().toString(16)})."
            }

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) {
                "Failed to allocate ${width}x${height} EGL pbuffer surface (err=0x${EGL14.eglGetError().toString(16)})."
            }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
                "Failed to bind offscreen EGLContext (err=0x${EGL14.eglGetError().toString(16)})."
            }

            val maxTexSize = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexSize, 0)
            check(maxTexSize[0] <= 0 || (width <= maxTexSize[0] && height <= maxTexSize[0])) {
                "Bitmap ${width}x${height} exceeds GPU GL_MAX_TEXTURE_SIZE (${maxTexSize[0]})."
            }

            program.compile()

            val textures = IntArray(1)
            GLES30.glGenTextures(1, textures, 0)
            srcTexId = textures[0]
            check(srcTexId != 0) { "Failed to allocate GL input texture." }

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, source, 0)

            if (lutData != null) {
                lutTexId = LutTextureLoader.upload3dLut(lutData)
            }

            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            program.draw(
                inputTextureId = srcTexId,
                texMatrix = identity,
                grade = grade,
                viewportWidth = width,
                viewportHeight = height,
                lutTextureId = lutTexId,
                lutSize = lutData?.size ?: 0,
                lutDomainMin = lutData?.domainMin ?: floatArrayOf(0f, 0f, 0f),
                lutDomainMax = lutData?.domainMax ?: floatArrayOf(1f, 1f, 1f),
                timeSec = 0.42f
            )
            GLES30.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer)
            pixelBuffer.rewind()

            val output = createBitmap(width, height, Bitmap.Config.ARGB_8888)
            output.copyPixelsFromBuffer(pixelBuffer)
            output
        } finally {
            LutTextureLoader.deleteTexture(lutTexId)
            if (srcTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(srcTexId), 0)
            program.release()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            // Never call eglTerminate(EGL_DEFAULT_DISPLAY): it is process-shared with GLSurfaceView & HWUI.
        }
    }

    private fun chooseEglConfig(display: EGLDisplay, renderableType: Int): EGLConfig? {
        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, renderableType,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        return if (ok && numConfigs[0] > 0) configs[0] else null
    }
}
