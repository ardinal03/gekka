package com.aex.gekka.engine.shader

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.opengl.GLES30
import androidx.core.graphics.createBitmap
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lightweight reusable offscreen FBO snapshot helper (`~144×144` RGBA8) for capturing a single
 * raw ungraded OES camera frame on the active GL thread so `LookDrawer` preset cards can render
 * real visual previews with zero Camera2 stall and zero continuous GPU overhead.
 */
internal class PreviewSnapshotCapturer {
    private var fboId: Int = 0
    private var texId: Int = 0
    private var width: Int = 0
    private var height: Int = 0

    fun onContextLost() {
        fboId = 0
        texId = 0
        width = 0
        height = 0
    }

    fun captureOnGlThread(
        edgePx: Int,
        drawNeutralQuad: (Int, Int) -> Unit
    ): Bitmap? {
        val targetEdge = edgePx.coerceIn(64, 256)
        return captureRectOnGlThread(targetEdge, targetEdge) { w, h, _ ->
            drawNeutralQuad(w, h)
        }
    }

    /**
     * Captures an arbitrary aspect-matched offscreen FBO snapshot (up to `1920px` long edge) on the
     * active GL thread, passing the bound `fboId` so multi-pass shaders like [HalationBloomPass]
     * restore the snapshot FBO cleanly.
     */
    fun captureRectOnGlThread(
        targetWidth: Int,
        targetHeight: Int,
        drawQuad: (width: Int, height: Int, boundFboId: Int) -> Unit
    ): Bitmap? {
        val w = targetWidth.coerceIn(64, 1920)
        val h = targetHeight.coerceIn(64, 1920)
        if (!ensureResources(w, h)) return null

        val prevFbo = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, prevFbo, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        drawQuad(w, h, fboId)

        val rowBytes = w * 4
        val totalBytes = rowBytes * h
        return try {
            val rawBuffer = ByteBuffer.allocateDirect(totalBytes).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(
                0,
                0,
                w,
                h,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                rawBuffer
            )
            val glErr = GLES30.glGetError()
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prevFbo[0])
            if (glErr != GLES30.GL_NO_ERROR) {
                Timber.w("PreviewSnapshotCapturer glReadPixels error 0x%x (%dx%d)", glErr, w, h)
                return null
            }

            val pixels = ByteArray(totalBytes)
            rawBuffer.rewind()
            rawBuffer.get(pixels)

            // Flip GL bottom-origin rows into Android top-origin Bitmap rows in-place (1 row scratch).
            val rowScratch = ByteArray(rowBytes)
            val halfH = h / 2
            for (y in 0 until halfH) {
                val topOffset = y * rowBytes
                val bottomOffset = (h - 1 - y) * rowBytes
                System.arraycopy(pixels, topOffset, rowScratch, 0, rowBytes)
                System.arraycopy(pixels, bottomOffset, pixels, topOffset, rowBytes)
                System.arraycopy(rowScratch, 0, pixels, bottomOffset, rowBytes)
            }

            createBitmap(
                width = w,
                height = h,
                config = Bitmap.Config.ARGB_8888,
                hasAlpha = true,
                colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            ).also { bmp ->
                bmp.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
            }
        } catch (oom: OutOfMemoryError) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prevFbo[0])
            Timber.w(oom, "OOM allocating preview snapshot bitmap (%dx%d)", w, h)
            null
        } catch (err: IllegalStateException) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prevFbo[0])
            Timber.w(err, "Failed to capture preview snapshot bitmap (%dx%d)", w, h)
            null
        } catch (err: IllegalArgumentException) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prevFbo[0])
            Timber.w(err, "Failed to capture preview snapshot bitmap (%dx%d)", w, h)
            null
        }
    }

    fun releaseOnGlThread() {
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            texId = 0
        }
        if (fboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        width = 0
        height = 0
    }

    private fun ensureResources(w: Int, h: Int): Boolean {
        if (fboId != 0 && texId != 0 && width == w && height == h) return true
        releaseOnGlThread()

        val texArr = IntArray(1)
        val fboArr = IntArray(1)
        GLES30.glGenTextures(1, texArr, 0)
        GLES30.glGenFramebuffers(1, fboArr, 0)
        if (texArr[0] == 0 || fboArr[0] == 0) {
            if (texArr[0] != 0) GLES30.glDeleteTextures(1, texArr, 0)
            if (fboArr[0] != 0) GLES30.glDeleteFramebuffers(1, fboArr, 0)
            return false
        }

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texArr[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA,
            w,
            h,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboArr[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texArr[0],
            0
        )
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glDeleteTextures(1, texArr, 0)
            GLES30.glDeleteFramebuffers(1, fboArr, 0)
            return false
        }

        texId = texArr[0]
        fboId = fboArr[0]
        width = w
        height = h
        return true
    }
}
