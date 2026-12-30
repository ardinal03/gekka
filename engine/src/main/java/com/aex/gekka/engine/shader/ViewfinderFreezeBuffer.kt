package com.aex.gekka.engine.shader

import android.opengl.GLES30
import kotlin.math.roundToInt

/**
 * SRP GPU-to-GPU offscreen FBO snapshot buffer for [GekkaViewfinderSurface].
 * Captures the last live graded viewfinder frame on `ON_PAUSE` in `<0.3ms` (zero CPU readback,
 * zero Bitmap allocation) and blits it via `glBlitFramebuffer` across translucent Activity return
 * and Camera2 ISP cold-open warmup frames so the viewfinder NEVER flashes black on resume.
 */
internal class ViewfinderFreezeBuffer {
    private var fboId: Int = 0
    private var texId: Int = 0
    private var texWidth: Int = 0
    private var texHeight: Int = 0

    @Volatile
    var hasSnapshot: Boolean = false
        private set

    fun captureOnGlThread(
        targetWidth: Int,
        targetHeight: Int,
        renderToFbo: (width: Int, height: Int, boundFboId: Int) -> Unit
    ) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        val maxSide = maxOf(targetWidth, targetHeight)
        val scale = if (maxSide > MAX_SNAPSHOT_EDGE_PX) {
            MAX_SNAPSHOT_EDGE_PX.toFloat() / maxSide.toFloat()
        } else {
            1f
        }
        val desiredW = (targetWidth * scale).roundToInt().coerceAtLeast(2)
        val desiredH = (targetHeight * scale).roundToInt().coerceAtLeast(2)

        if (!ensureAllocated(desiredW, desiredH)) {
            hasSnapshot = false
            return
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glViewport(0, 0, texWidth, texHeight)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        renderToFbo(texWidth, texHeight, fboId)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        hasSnapshot = true
    }

    fun blitToScreenOnGlThread(dstX: Int, dstY: Int, dstW: Int, dstH: Int): Boolean {
        if (!hasSnapshot || fboId == 0 || texWidth <= 0 || texHeight <= 0 || dstW <= 0 || dstH <= 0) {
            return false
        }
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboId)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
        GLES30.glBlitFramebuffer(
            0,
            0,
            texWidth,
            texHeight,
            dstX,
            dstY,
            dstX + dstW,
            dstY + dstH,
            GLES30.GL_COLOR_BUFFER_BIT,
            GLES30.GL_LINEAR
        )
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
        return true
    }

    fun onContextLost() {
        hasSnapshot = false
        fboId = 0
        texId = 0
        texWidth = 0
        texHeight = 0
    }

    fun releaseOnGlThread() {
        hasSnapshot = false
        if (fboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            texId = 0
        }
        texWidth = 0
        texHeight = 0
    }

    private fun ensureAllocated(width: Int, height: Int): Boolean {
        if (fboId != 0 && texId != 0 && texWidth == width && texHeight == height) {
            return true
        }
        releaseOnGlThread()

        val texArr = IntArray(1)
        GLES30.glGenTextures(1, texArr, 0)
        val newTex = texArr[0]
        if (newTex == 0) return false

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, newTex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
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

        val fboArr = IntArray(1)
        GLES30.glGenFramebuffers(1, fboArr, 0)
        val newFbo = fboArr[0]
        if (newFbo == 0) {
            GLES30.glDeleteTextures(1, intArrayOf(newTex), 0)
            return false
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, newFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            newTex,
            0
        )
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(newFbo), 0)
            GLES30.glDeleteTextures(1, intArrayOf(newTex), 0)
            return false
        }

        fboId = newFbo
        texId = newTex
        texWidth = width
        texHeight = height
        return true
    }

    private companion object {
        private const val MAX_SNAPSHOT_EDGE_PX = 1080
    }
}
