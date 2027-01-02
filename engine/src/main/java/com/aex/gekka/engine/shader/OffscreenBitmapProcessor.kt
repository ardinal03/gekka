package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import androidx.annotation.GuardedBy
import androidx.core.graphics.createBitmap
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Headless EGL14 offscreen OpenGL ES 3.2 processor for still photos and Gallery Re-Preset Editor.
 * Uses a tiny `1x1` pbuffer + full-resolution FBO (`GL_FRAMEBUFFER`) color attachment so high-MP
 * S25 Ultra photos work up to `GL_MAX_TEXTURE_SIZE` without hitting driver `EGL_MAX_PBUFFER` limits.
 */
@Singleton
class OffscreenBitmapProcessor @Inject constructor() {

    @GuardedBy("renderLock")
    private val renderLock = Any()

    fun render(
        source: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData? = null
    ): Bitmap = synchronized(renderLock) {
        require(!source.isRecycled) { "Cannot grade a recycled source bitmap." }

        // Ensure GLUtils.texImage2D receives a software ARGB_8888 bitmap (HARDWARE bitmaps throw)
        val tempSoftwareCopy: Bitmap? = if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false)
                ?: error("Failed to convert source bitmap (${source.config}) to software ARGB_8888.")
        } else {
            null
        }
        val uploadBitmap = tempSoftwareCopy ?: source
        val width = uploadBitmap.width.coerceAtLeast(1)
        val height = uploadBitmap.height.coerceAtLeast(1)
        require(width.toLong() * height.toLong() * 4L <= Int.MAX_VALUE) {
            "Bitmap dimensions ${width}x${height} overflow 32-bit pixel buffer."
        }

        val display = HeadlessEglDisplay.acquireInitializedDisplay()
        val prevDisplay = EGL14.eglGetCurrentDisplay()
        val prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        val prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
        val prevContext = EGL14.eglGetCurrentContext()

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var madeCurrent = false
        val program = GekkaShaderProgram(isExternalOes = false)
        val halationPass = HalationBloomPass(isExternalOes = false)
        var srcTexId = 0
        var fboTexId = 0
        var fboId = 0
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

            // Tiny 1x1 pbuffer purely to make the EGLContext current; actual rendering uses an FBO.
            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) {
                "Failed to allocate 1x1 EGL pbuffer surface (err=0x${EGL14.eglGetError().toString(16)})."
            }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
                "Failed to bind offscreen EGLContext (err=0x${EGL14.eglGetError().toString(16)})."
            }
            madeCurrent = true

            val maxTexSize = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexSize, 0)
            check(maxTexSize[0] <= 0 || (width <= maxTexSize[0] && height <= maxTexSize[0])) {
                "Bitmap ${width}x${height} exceeds GPU GL_MAX_TEXTURE_SIZE (${maxTexSize[0]})."
            }

            GLES30.glGetError()
            program.compile()
            if (grade.halation > 0.001f) {
                halationPass.compile()
            }

            val textures = IntArray(2)
            GLES30.glGenTextures(2, textures, 0)
            srcTexId = textures[0]
            fboTexId = textures[1]
            check(srcTexId != 0 && fboTexId != 0) { "Failed to allocate GL textures." }

            // 1. Upload input bitmap texture
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, uploadBitmap, 0)

            // 2. Allocate full-resolution FBO color attachment
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA8,
                width,
                height,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null
            )
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

            val fbos = IntArray(1)
            GLES30.glGenFramebuffers(1, fbos, 0)
            fboId = fbos[0]
            check(fboId != 0) { "Failed to allocate GL framebuffer." }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                fboTexId,
                0
            )
            val fbStatus = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(fbStatus == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                "Offscreen FBO incomplete (status=0x${fbStatus.toString(16)})."
            }
            val uploadErr = GLES30.glGetError()
            check(uploadErr == GLES30.GL_NO_ERROR) {
                "Offscreen GL error before LUT upload (err=0x${uploadErr.toString(16)})."
            }

            if (lutData != null) {
                lutTexId = LutTextureLoader.upload3dLut(lutData)
                if (lutTexId == 0) {
                    Timber.w("OffscreenBitmapProcessor failed to upload 3D LUT texture")
                }
            }

            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            val halationTexId = if (grade.halation > 0.001f) {
                halationPass.render(
                    inputTextureId = srcTexId,
                    texMatrix = identity,
                    viewportWidth = width,
                    viewportHeight = height,
                    restoreFboId = fboId
                )
            } else {
                0
            }
            program.draw(
                inputTextureId = srcTexId,
                texMatrix = identity,
                grade = grade,
                viewportWidth = width,
                viewportHeight = height,
                lutTextureId = lutTexId,
                lutSize = if (lutTexId != 0) lutData?.size ?: 0 else 0,
                lutDomainMin = lutData?.domainMin ?: floatArrayOf(0f, 0f, 0f),
                lutDomainMax = lutData?.domainMax ?: floatArrayOf(1f, 1f, 1f),
                timeSec = 0.42f,
                halationTextureId = halationTexId
            )
            GLES30.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer)
            val glErr = GLES30.glGetError()
            check(glErr == GLES30.GL_NO_ERROR) {
                "OpenGL ES offscreen render failed (err=0x${glErr.toString(16)})."
            }
            pixelBuffer.rewind()

            val output = createBitmap(
                width = width,
                height = height,
                config = Bitmap.Config.ARGB_8888,
                hasAlpha = true,
                colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            )
            output.copyPixelsFromBuffer(pixelBuffer)
            output
        } finally {
            if (madeCurrent) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                if (fboId != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
                LutTextureLoader.deleteTexture(lutTexId)
                if (srcTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(srcTexId), 0)
                if (fboTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(fboTexId), 0)
                halationPass.release()
                program.release()
                if (prevContext != EGL14.EGL_NO_CONTEXT && prevDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(prevDisplay, prevDraw, prevRead, prevContext)
                } else {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                }
            }
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            if (tempSoftwareCopy != null && !tempSoftwareCopy.isRecycled) {
                tempSoftwareCopy.recycle()
            }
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
