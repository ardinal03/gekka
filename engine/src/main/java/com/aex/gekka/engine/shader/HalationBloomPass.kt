package com.aex.gekka.engine.shader

import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.Matrix
import com.aex.gekka.domain.model.GekkaConstants.ShaderUniforms
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Lightweight 1/8-resolution multi-pass separable Gaussian bloom/halation FBO pipeline.
 * Shared identically by live OES Viewfinder/Video ([PresetGlRenderer]) and headless 2D still
 * Capture/Editor ([OffscreenBitmapProcessor]) for 100% WYSIWYG optical glow parity.
 */
internal class HalationBloomPass(private val isExternalOes: Boolean) {

    private var extractProgramId: Int = 0
    private var blurProgramId: Int = 0
    private var extractTexMatrixLoc: Int = -1
    private var extractInputTexLoc: Int = -1
    private var blurTexMatrixLoc: Int = -1
    private var blurInputTexLoc: Int = -1
    private var blurDirLoc: Int = -1

    private var fboA: Int = 0
    private var fboB: Int = 0
    private var texA: Int = 0
    private var texB: Int = 0
    private var allocatedW: Int = 0
    private var allocatedH: Int = 0

    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val quadBuffer: FloatBuffer = createQuadBuffer()

    fun onContextLost() {
        extractProgramId = 0
        blurProgramId = 0
        fboA = 0
        fboB = 0
        texA = 0
        texB = 0
        allocatedW = 0
        allocatedH = 0
    }

    fun compile() {
        if (extractProgramId != 0 || blurProgramId != 0) {
            release()
        }
        extractProgramId = linkProgram(
            ShaderSources.buildHalationExtractShader(isExternalOes)
        )
        blurProgramId = linkProgram(
            ShaderSources.HALATION_BLUR_FRAGMENT_SHADER
        )
        extractTexMatrixLoc = GLES30.glGetUniformLocation(extractProgramId, ShaderUniforms.TEX_MATRIX)
        extractInputTexLoc = GLES30.glGetUniformLocation(extractProgramId, ShaderUniforms.INPUT_TEX)
        blurTexMatrixLoc = GLES30.glGetUniformLocation(blurProgramId, ShaderUniforms.TEX_MATRIX)
        blurInputTexLoc = GLES30.glGetUniformLocation(blurProgramId, ShaderUniforms.INPUT_TEX)
        blurDirLoc = GLES30.glGetUniformLocation(blurProgramId, ShaderUniforms.BLUR_DIRECTION)
    }

    /**
     * Runs highlight extraction + horizontal & vertical separable Gaussian blur into an internal
     * 1/8-res FBO texture and restores [restoreFboId]. Returns the blurred bloom texture ID (`0`
     * if unavailable).
     */
    fun render(
        inputTextureId: Int,
        texMatrix: FloatArray,
        viewportWidth: Int,
        viewportHeight: Int,
        restoreFboId: Int = 0
    ): Int {
        if (extractProgramId == 0 || blurProgramId == 0 || inputTextureId == 0) return 0
        val [targetW, targetH] = computeBloomSize(viewportWidth, viewportHeight)
        if (!ensureBuffers(targetW, targetH)) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, restoreFboId)
            return 0
        }

        val inputTarget = if (isExternalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES30.GL_TEXTURE_2D
        GLES30.glViewport(0, 0, targetW, targetH)

        // Pass 1: Extract bright highlight energy -> texA (fboA)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboA)
        GLES30.glUseProgram(extractProgramId)
        GLES30.glUniformMatrix4fv(extractTexMatrixLoc, 1, false, texMatrix, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(inputTarget, inputTextureId)
        GLES30.glUniform1i(extractInputTexLoc, 0)
        drawQuad()
        GLES30.glBindTexture(inputTarget, 0)

        // Pass 2: Horizontal separable Gaussian blur (texA -> texB)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboB)
        GLES30.glUseProgram(blurProgramId)
        GLES30.glUniformMatrix4fv(blurTexMatrixLoc, 1, false, identityMatrix, 0)
        GLES30.glUniform2f(blurDirLoc, 1.35f / targetW.toFloat(), 0f)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texA)
        GLES30.glUniform1i(blurInputTexLoc, 0)
        drawQuad()

        // Pass 3: Vertical separable Gaussian blur (texB -> texA)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboA)
        GLES30.glUniform2f(blurDirLoc, 0f, 1.35f / targetH.toFloat())
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texB)
        drawQuad()

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glUseProgram(0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, restoreFboId)
        return texA
    }

    fun release() {
        releaseBuffers()
        if (extractProgramId != 0) {
            GLES30.glDeleteProgram(extractProgramId)
            extractProgramId = 0
        }
        if (blurProgramId != 0) {
            GLES30.glDeleteProgram(blurProgramId)
            blurProgramId = 0
        }
    }

    private fun ensureBuffers(width: Int, height: Int): Boolean {
        if (fboA != 0 && fboB != 0 && texA != 0 && texB != 0 && allocatedW == width && allocatedH == height) {
            return true
        }
        releaseBuffers()
        val fbos = IntArray(2)
        val texs = IntArray(2)
        GLES30.glGenFramebuffers(2, fbos, 0)
        GLES30.glGenTextures(2, texs, 0)
        if (fbos[0] == 0 || fbos[1] == 0 || texs[0] == 0 || texs[1] == 0) {
            GLES30.glDeleteFramebuffers(2, fbos, 0)
            GLES30.glDeleteTextures(2, texs, 0)
            return false
        }
        fboA = fbos[0]
        fboB = fbos[1]
        texA = texs[0]
        texB = texs[1]
        val okA = attachColorTexture(fboA, texA, width, height)
        val okB = attachColorTexture(fboB, texB, width, height)
        if (!okA || !okB) {
            releaseBuffers()
            return false
        }
        allocatedW = width
        allocatedH = height
        return true
    }

    private fun attachColorTexture(fboId: Int, texId: Int, width: Int, height: Int): Boolean {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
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
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texId,
            0
        )
        return GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
    }

    private fun releaseBuffers() {
        if (fboA != 0 || fboB != 0) {
            GLES30.glDeleteFramebuffers(2, intArrayOf(fboA, fboB), 0)
            fboA = 0
            fboB = 0
        }
        if (texA != 0 || texB != 0) {
            GLES30.glDeleteTextures(2, intArrayOf(texA, texB), 0)
            texA = 0
            texB = 0
        }
        allocatedW = 0
        allocatedH = 0
    }

    private fun drawQuad() {
        val strideBytes = 4 * 4
        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, strideBytes, quadBuffer)
        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, strideBytes, quadBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun linkProgram(fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, ShaderSources.VERTEX_SHADER_QUAD)
        val fs = try {
            compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        } catch (err: IllegalStateException) {
            GLES30.glDeleteShader(vs)
            throw err
        }
        val program = GLES30.glCreateProgram()
        if (program == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            error("Failed to create Halation GLSL program.")
        }
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            error("Failed to link Halation GLSL program: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) error("Failed to allocate Halation GLSL shader.")
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Failed to compile Halation GLSL shader ($type): $log")
        }
        return shader
    }

    companion object {
        private const val MAX_BLOOM_LONG_EDGE = 256
        private const val MIN_BLOOM_EDGE = 48

        internal fun computeBloomSize(viewportWidth: Int, viewportHeight: Int): Pair<Int, Int> {
            val w = viewportWidth.coerceAtLeast(1)
            val h = viewportHeight.coerceAtLeast(1)
            val longEdge = max(w, h)
            val targetLong = (longEdge / 8).coerceIn(MIN_BLOOM_EDGE, MAX_BLOOM_LONG_EDGE)
            val scale = targetLong.toFloat() / longEdge.toFloat()
            val outW = (w * scale).roundToInt().coerceIn(MIN_BLOOM_EDGE, MAX_BLOOM_LONG_EDGE)
            val outH = (h * scale).roundToInt().coerceIn(MIN_BLOOM_EDGE, MAX_BLOOM_LONG_EDGE)
            return outW to outH
        }

        private fun createQuadBuffer(): FloatBuffer {
            val vertices = floatArrayOf(
                -1f, -1f, 0f, 0f,
                1f, -1f, 1f, 0f,
                -1f, 1f, 0f, 1f,
                1f, 1f, 1f, 1f
            )
            return ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(vertices)
                    position(0)
                }
        }
    }
}
