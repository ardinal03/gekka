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
import androidx.annotation.GuardedBy
import androidx.core.graphics.createBitmap
import com.aex.gekka.engine.camera.RawSensorMetadata
import timber.log.Timber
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

    @GuardedBy("lock")
    private val lock = Any()

    fun developToJpegBytes(
        frames: List<RawFrameBuffer>,
        metadata: RawSensorMetadata
    ): ByteArray = synchronized(lock) {
        require(frames.isNotEmpty()) { "At least one RAW frame is required." }
        val width = frames.first().width
        val height = frames.first().height
        require(width >= 6 && height >= 6) { "RAW frame dimensions too small for 5x5 demosaic: ${width}x${height}." }
        val totalBytesLong = width.toLong() * height.toLong() * 4L
        require(totalBytesLong <= Int.MAX_VALUE) { "RAW frame buffer size overflow: ${width}x${height}." }
        val minBytes = width * height * 2
        frames.forEachIndexed { index, frame ->
            require(frame.width == width && frame.height == height) {
                "RAW frame[$index] dimensions ${frame.width}x${frame.height} do not match ${width}x${height}."
            }
            require(frame.buffer.capacity() >= minBytes) {
                "RAW frame[$index] buffer capacity ${frame.buffer.capacity()} < expected $minBytes."
            }
        }

        val display = HeadlessEglDisplay.acquireInitializedDisplay()
        val prevDisplay = EGL14.eglGetCurrentDisplay()
        val prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        val prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
        val prevContext = EGL14.eglGetCurrentContext()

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
            check(context != EGL14.EGL_NO_CONTEXT) {
                "Failed to create ES3 EGLContext (err=0x${EGL14.eglGetError().toString(16)})."
            }
            surface = EGL14.eglCreatePbufferSurface(
                display,
                config,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                0
            )
            check(surface != EGL14.EGL_NO_SURFACE) {
                "Failed to create 1x1 EGL pbuffer surface (err=0x${EGL14.eglGetError().toString(16)})."
            }
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
                "eglMakeCurrent failed (err=0x${EGL14.eglGetError().toString(16)})."
            }
            madeCurrent = true

            val maxTexSize = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexSize, 0)
            check(maxTexSize[0] <= 0 || (width <= maxTexSize[0] && height <= maxTexSize[0])) {
                "RAW frame ${width}x${height} exceeds GPU GL_MAX_TEXTURE_SIZE (${maxTexSize[0]})."
            }

            GLES30.glGetError()
            mergeProg = compileProgram(OrganicRawShaders.RAW_MERGE_FRAGMENT_SHADER)
            devProg = compileProgram(OrganicRawShaders.RAW_DEVELOP_FRAGMENT_SHADER)
            denoiseProg = compileProgram(OrganicRawShaders.CHROMA_DENOISE_FRAGMENT_SHADER)

            GLES30.glGenTextures(texIds.size, texIds, 0)
            GLES30.glGenFramebuffers(fboIds.size, fboIds, 0)
            check(texIds.all { it != 0 } && fboIds.all { it != 0 }) {
                "Failed to allocate RAW GPU textures/FBOs."
            }

            val refRawTex = texIds[0]
            val candRawTex = texIds[1]
            val accumTex = texIds[2]
            val devTex = texIds[3]
            val lscTex = texIds[4]

            // Upload reference frame as GL_R16UI
            uploadRaw16Ui(refRawTex, width, height, frames[0].buffer)
            checkGlError("uploadRaw16Ui(ref)")

            val floatFormat = resolveFloatInternalFormat()
            // Prepare float Bayer texture (either merged or direct normalized from frame 0)
            allocateFloatTex(accumTex, width, height, floatFormat)
            checkGlError("allocateFloatTex(accum)")
            val normalizerScale: Float
            val canMerge = frames.size > 1 && canRenderToFloatFbo(fboIds[0], accumTex, width, height)
            if (!canMerge) {
                if (frames.size > 1) {
                    Timber.w("Float FBO incomplete on device; falling back to single-frame RAW develop")
                }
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
                allocateFloatTex(devTex, width, height, floatFormat)
                var srcAccum = accumTex
                var dstAccum = devTex
                for (i in 1 until frames.size) {
                    uploadRaw16Ui(pingTex, width, height, frames[i].buffer)
                    bindFbo(fboIds[0], dstAccum, width, height)
                    GLES30.glUseProgram(mergeProg)
                    bindTexUnit(0, refRawTex)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(mergeProg, "uRefBayer"), 0)
                    bindTexUnit(1, pingTex)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(mergeProg, "uFrameBayer"), 1)
                    bindTexUnit(2, srcAccum)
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
                    GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboIds[0])
                    GLES30.glFramebufferTexture2D(GLES30.GL_READ_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, srcAccum, 0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, accumTex)
                    GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height)
                    GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
                    GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
                }
                normalizerScale = metadata.whiteLevel / frames.size.toFloat()
            }

            // Upload LSC map (or 1x1 white)
            uploadLscTexture(lscTex, metadata)
            checkGlError("uploadLscTexture")

            // Pass 2: Demosaic + Color + Filmic
            allocateRgba8Tex(devTex, width, height)
            bindFbo(fboIds[1], devTex, width, height)
            GLES30.glUseProgram(devProg)
            bindTexUnit(0, accumTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(devProg, "uBayerTex"), 0)
            bindTexUnit(1, lscTex)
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
            bindTexUnit(0, devTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(denoiseProg, "uDevelopedTex"), 0)
            GLES30.glUniform2i(GLES30.glGetUniformLocation(denoiseProg, "uTexSize"), width, height)
            drawQuad()
            checkGlError("denoisePass")

            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            checkGlError("glReadPixels")
            pixels.rewind()

            val rawBitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(ColorSpace.Named.SRGB))
            var upright: Bitmap? = null
            try {
                rawBitmap.copyPixelsFromBuffer(pixels)
                upright = rotateBitmapIfNeeded(rawBitmap, metadata.jpegOrientationDegrees)
                val out = ByteArrayOutputStream(width * height / 3)
                upright.compress(Bitmap.CompressFormat.JPEG, 96, out)
                out.toByteArray()
            } finally {
                if (upright != null && upright !== rawBitmap) {
                    upright.recycle()
                }
                rawBitmap.recycle()
            }
        } finally {
            if (madeCurrent) {
                if (mergeProg != 0) GLES30.glDeleteProgram(mergeProg)
                if (devProg != 0) GLES30.glDeleteProgram(devProg)
                if (denoiseProg != 0) GLES30.glDeleteProgram(denoiseProg)
                GLES30.glDeleteTextures(texIds.size, texIds, 0)
                GLES30.glDeleteFramebuffers(fboIds.size, fboIds, 0)
                if (prevContext != EGL14.EGL_NO_CONTEXT && prevDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(prevDisplay, prevDraw, prevRead, prevContext)
                } else {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                }
            }
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        }
    }

    private fun rotateBitmapIfNeeded(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun uploadRaw16Ui(texId: Int, w: Int, h: Int, buf: ByteBuffer) {
        val src = buf.duplicate().apply { rewind() }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 2)
        try {
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R16UI, w, h, 0, GLES30.GL_RED_INTEGER, GLES30.GL_UNSIGNED_SHORT, src)
        } finally {
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        }
    }

    private fun raw16ToFloatBuffer(buf: ByteBuffer, count: Int, whiteLevel: Float): FloatBuffer {
        val src = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN).apply { rewind() }
        val shortBuf = src.asShortBuffer()
        val outFloatBuf = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val invWhite = 1.0f / whiteLevel.coerceAtLeast(1f)
        for (i in 0 until count) {
            outFloatBuf.put((shortBuf.get(i).toInt() and 0xFFFF) * invWhite)
        }
        outFloatBuf.rewind()
        return outFloatBuf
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

    private fun resolveFloatInternalFormat(): Int {
        val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
        return if ("GL_EXT_color_buffer_float" in exts) GLES30.GL_R32F else GLES30.GL_R16F
    }

    private fun canRenderToFloatFbo(fboId: Int, texId: Int, w: Int, h: Int): Boolean {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texId, 0)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        return status == GLES30.GL_FRAMEBUFFER_COMPLETE && w > 0 && h > 0
    }

    private fun allocateFloatTex(texId: Int, w: Int, h: Int, internalFormat: Int) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFormat, w, h, 0, GLES30.GL_RED, GLES30.GL_FLOAT, null)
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
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            "RAW GPU FBO incomplete (status=0x${status.toString(16)})"
        }
        GLES30.glViewport(0, 0, w, h)
    }

    private fun bindTexUnit(unit: Int, texId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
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

    private fun checkGlError(stage: String) {
        val err = GLES30.glGetError()
        check(err == GLES30.GL_NO_ERROR) {
            "OrganicRawGpuProcessor GL error 0x${err.toString(16)} at $stage"
        }
    }

    private fun compileProgram(fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, OrganicRawShaders.FULLSCREEN_VERTEX_SHADER)
        val fs = try {
            compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        } catch (err: IllegalStateException) {
            GLES30.glDeleteShader(vs)
            throw err
        }
        val prog = GLES30.glCreateProgram()
        if (prog == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            error("glCreateProgram failed.")
        }
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            Timber.e("RAW shader program link failed: %s", info)
            error("RAW shader program link failed: $info")
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        check(shader != 0) { "glCreateShader failed for type $type." }
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            Timber.e("RAW shader compile failed: %s", info)
            error("RAW shader compile failed: $info")
        }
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
