package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import androidx.core.graphics.createBitmap
import com.aex.gekka.engine.camera.RawSensorMetadata
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

internal data class RawFrameBuffer(
    val width: Int,
    val height: Int,
    val buffer: ByteBuffer
)

/**
 * Headless EGL14 OpenGL ES 3.2 processor for `RAW Organik` (`RAW_SENSOR` -> organic sRGB JPEG).
 * Runs multi-frame ghost-rejected Bayer merge, Malvar-He-Cutler 5x5 demosaic, lens shading,
 * Camera2 color matrix, gentle filmic roll-off, and YCbCr chroma-only denoise.
 */
internal class OrganicRawGpuProcessor {

    private val lock = Any()

    fun developToJpegBytes(
        frames: List<RawFrameBuffer>,
        metadata: RawSensorMetadata
    ): ByteArray = synchronized(lock) {
        require(frames.isNotEmpty()) { "At least one RAW frame is required." }
        val width = frames.first().width
        val height = frames.first().height

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "EGL display unavailable." }
        val version = IntArray(2)
        EGL14.eglInitialize(display, version, 0, version, 1)

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var madeCurrent = false

        val texIds = IntArray(5)
        val fboIds = IntArray(3)
        var mergeProg = 0
        var devProg = 0
        var denoiseProg = 0

        try {
            val config = chooseEglConfig(display) ?: error("No ES3 EGLConfig found.")
            context = EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
                0
            )
            surface = EGL14.eglCreatePbufferSurface(
                display,
                config,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                0
            )
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed." }
            madeCurrent = true

            mergeProg = compileProgram(OrganicRawShaders.FULLSCREEN_VERTEX_SHADER, OrganicRawShaders.RAW_MERGE_FRAGMENT_SHADER)
            devProg = compileProgram(OrganicRawShaders.FULLSCREEN_VERTEX_SHADER, OrganicRawShaders.RAW_DEVELOP_FRAGMENT_SHADER)
            denoiseProg = compileProgram(OrganicRawShaders.FULLSCREEN_VERTEX_SHADER, OrganicRawShaders.CHROMA_DENOISE_FRAGMENT_SHADER)

            GLES30.glGenTextures(texIds.size, texIds, 0)
            GLES30.glGenFramebuffers(fboIds.size, fboIds, 0)

            val refRawTex = texIds[0]
            val candRawTex = texIds[1]
            val accumTex = texIds[2]
            val devTex = texIds[3]
            val lscTex = texIds[4]

            // Upload reference frame as GL_R16UI
            uploadRaw16Ui(refRawTex, width, height, frames[0].buffer)

            // Prepare float Bayer texture (either merged or direct normalized from frame 0)
            allocateFloatTex(accumTex, GLES30.GL_R32F, GLES30.GL_RED, width, height)
            val normalizerScale: Float
            if (frames.size == 1) {
                // Upload single frame directly as normalized R16F/R32F via float buffer
                val floatBuf = raw16ToFloatBuffer(frames[0].buffer, width * height, metadata.whiteLevel)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, accumTex)
                GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES30.GL_RED, GLES30.GL_FLOAT, floatBuf)
                normalizerScale = metadata.whiteLevel
            } else {
                // Initialize accumTex with normalized frame 0, then merge remaining frames
                val initBuf = raw16ToFloatBuffer(frames[0].buffer, width * height, metadata.whiteLevel)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, accumTex)
                GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES30.GL_RED, GLES30.GL_FLOAT, initBuf)

                val pingTex = candRawTex // reuse for cand upload; ping-pong via devTex
                allocateFloatTex(devTex, GLES30.GL_R32F, GLES30.GL_RED, width, height)
                var srcAccum = accumTex
                var dstAccum = devTex
                for (i in 1 until frames.size) {
                    uploadRaw16Ui(pingTex, width, height, frames[i].buffer)
                    bindFbo(fboIds[0], dstAccum, width, height)
                    GLES30.glUseProgram(mergeProg)
                    bindTexUnit(0, GLES30.GL_TEXTURE_2D, refRawTex)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(mergeProg, "uRefBayer"), 0)
                    bindTexUnit(1, GLES30.GL_TEXTURE_2D, pingTex)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(mergeProg, "uFrameBayer"), 1)
                    bindTexUnit(2, GLES30.GL_TEXTURE_2D, srcAccum)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(mergeProg, "uAccumTex"), 2)
                    GLES30.glUniform1f(GLES30.glGetUniformLocation(mergeProg, "uAccumWeight"), i.toFloat())
                    GLES30.glUniform1f(GLES30.glGetUniformLocation(mergeProg, "uFrameWhite"), metadata.whiteLevel)
                    GLES30.glUniform2i(GLES30.glGetUniformLocation(mergeProg, "uTexSize"), width, height)
                    drawQuad()
                    val tmp = srcAccum
                    srcAccum = dstAccum
                    dstAccum = tmp
                }
                if (srcAccum != accumTex) {
                    // Copy back or just use srcAccum as input; easier: ensure accumTex holds result
                    GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboIds[0])
                    GLES30.glFramebufferTexture2D(GLES30.GL_READ_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, srcAccum, 0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, accumTex)
                    GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height)
                }
                normalizerScale = metadata.whiteLevel / frames.size.toFloat()
            }

            // Upload LSC map (or 1x1 white)
            uploadLscTexture(lscTex, metadata)

            // Pass 2: Demosaic + Color + Filmic
            allocateRgba8Tex(devTex, width, height)
            bindFbo(fboIds[1], devTex, width, height)
            GLES30.glUseProgram(devProg)
            bindTexUnit(0, GLES30.GL_TEXTURE_2D, accumTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(devProg, "uBayerTex"), 0)
            bindTexUnit(1, GLES30.GL_TEXTURE_2D, lscTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(devProg, "uLscTex"), 1)
            GLES30.glUniform4fv(GLES30.glGetUniformLocation(devProg, "uBlackLevel"), 1, metadata.blackLevel, 0)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(devProg, "uWhiteLevel"), metadata.whiteLevel)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(devProg, "uNormalizerScale"), normalizerScale)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(devProg, "uCfaPattern"), metadata.cfaPattern)
            GLES30.glUniform3fv(GLES30.glGetUniformLocation(devProg, "uWbGains"), 1, metadata.wbGains, 0)
            GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(devProg, "uColorMatrix"), 1, true, metadata.colorMatrixSrgb, 0)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(devProg, "uZoomCropFactor"), metadata.digitalZoomCropFactor)
            GLES30.glUniform2i(GLES30.glGetUniformLocation(devProg, "uTexSize"), width, height)
            drawQuad()

            // Pass 3: Chroma-only denoise into final RGBA8 FBO
            val outTex = candRawTex
            allocateRgba8Tex(outTex, width, height)
            bindFbo(fboIds[2], outTex, width, height)
            GLES30.glUseProgram(denoiseProg)
            bindTexUnit(0, GLES30.GL_TEXTURE_2D, devTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(denoiseProg, "uDevelopedTex"), 0)
            GLES30.glUniform2i(GLES30.glGetUniformLocation(denoiseProg, "uTexSize"), width, height)
            drawQuad()

            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            pixels.rewind()

            val rawBitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(ColorSpace.Named.SRGB))
            rawBitmap.copyPixelsFromBuffer(pixels)

            val upright = rotateBitmapIfNeeded(rawBitmap, metadata.jpegOrientationDegrees)
            if (upright !== rawBitmap) rawBitmap.recycle()

            val out = ByteArrayOutputStream(width * height / 3)
            upright.compress(Bitmap.CompressFormat.JPEG, 96, out)
            upright.recycle()
            out.toByteArray()
        } finally {
            if (madeCurrent) {
                if (mergeProg != 0) GLES30.glDeleteProgram(mergeProg)
                if (devProg != 0) GLES30.glDeleteProgram(devProg)
                if (denoiseProg != 0) GLES30.glDeleteProgram(denoiseProg)
                GLES30.glDeleteTextures(texIds.size, texIds, 0)
                GLES30.glDeleteFramebuffers(fboIds.size, fboIds, 0)
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
    }

    private fun rotateBitmapIfNeeded(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun uploadRaw16Ui(texId: Int, w: Int, h: Int, buf: ByteBuffer) {
        buf.rewind()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R16UI, w, h, 0, GLES30.GL_RED_INTEGER, GLES30.GL_UNSIGNED_SHORT, buf)
    }

    private fun raw16ToFloatBuffer(buf: ByteBuffer, count: Int, whiteLevel: Float): FloatBuffer {
        buf.rewind()
        val shortBuf = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val floats = FloatArray(count)
        val invWhite = 1.0f / whiteLevel.coerceAtLeast(1f)
        for (i in 0 until count) {
            floats[i] = (shortBuf.get(i).toInt() and 0xFFFF) * invWhite
        }
        return ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floats)
            rewind()
        }
    }

    private fun uploadLscTexture(texId: Int, meta: RawSensorMetadata) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val map = meta.lensShadingMap
        if (map != null && meta.lensShadingCols > 0 && meta.lensShadingRows > 0) {
            val fb = ByteBuffer.allocateDirect(map.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(map).apply { rewind() }
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, meta.lensShadingCols, meta.lensShadingRows, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, fb)
        } else {
            val fb = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asFloatBuffer().put(floatArrayOf(1f, 1f, 1f, 1f)).apply { rewind() }
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, fb)
        }
    }

    private fun allocateFloatTex(texId: Int, internalFmt: Int, fmt: Int, w: Int, h: Int) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, fmt, GLES30.GL_FLOAT, null)
    }

    private fun allocateRgba8Tex(texId: Int, w: Int, h: Int) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
    }

    private fun bindFbo(fboId: Int, texId: Int, w: Int, h: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texId, 0)
        GLES30.glViewport(0, 0, w, h)
    }

    private fun bindTexUnit(unit: Int, target: Int, texId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(target, texId)
    }

    private fun drawQuad() {
        val verts = floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(verts).apply { rewind() }
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glEnableVertexAttribArray(1)
        vb.position(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, vb)
        vb.position(2)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, vb)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun compileProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    private fun chooseEglConfig(display: EGLDisplay): EGLConfig? {
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] <= 0) return null
        return configs[0]
    }
}
