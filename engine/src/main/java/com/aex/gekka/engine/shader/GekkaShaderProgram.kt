package com.aex.gekka.engine.shader

import android.opengl.GLES11Ext
import android.opengl.GLES30
import com.aex.gekka.domain.model.GekkaConstants.ShaderUniforms
import com.aex.gekka.domain.model.ResolvedShaderGrade
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Compiled GLSL ES 3.00 shader program wrapping Gekka's shared grading uniforms & fullscreen quad geometry.
 */
internal class GekkaShaderProgram(private val isExternalOes: Boolean) {

    private var programId: Int = 0
    private var dummyLutTexId: Int = 0
    private var dummyHalationTexId: Int = 0
    private val quadBuffer: FloatBuffer = createQuadBuffer()

    private var uTexMatrixLoc = -1
    private var uInputTexLoc = -1
    private var uLutTexLoc = -1
    private var uHasLutLoc = -1
    private var uLutSizeLoc = -1
    private var uLutDomainMinLoc = -1
    private var uLutDomainMaxLoc = -1
    private var uIntensityLoc = -1
    private var uExposureLoc = -1
    private var uContrastLoc = -1
    private var uHighlightsLoc = -1
    private var uShadowsLoc = -1
    private var uWarmthLoc = -1
    private var uTintLoc = -1
    private var uSaturationLoc = -1
    private var uVibranceLoc = -1
    private var uClarityLoc = -1
    private var uGrainLoc = -1
    private var uGrainChromaLoc = -1
    private var uHalationLoc = -1
    private var uHalationTintLoc = -1
    private var uHasHalationTexLoc = -1
    private var uHalationTexLoc = -1
    private var uVignetteLoc = -1
    private var uFadeBlackLoc = -1
    private var uTimeSecLoc = -1
    private var uTexelSizeLoc = -1
    private var uViewportAspectLoc = -1
    private var uBlurAmountLoc = -1
    private var uHighlightRollOffLoc = -1
    private var uSkinProtectionLoc = -1
    private var uChromaticAberrationLoc = -1

    fun onContextLost() {
        programId = 0
        dummyLutTexId = 0
        dummyHalationTexId = 0
    }

    fun compile() {
        if (programId != 0 || dummyLutTexId != 0 || dummyHalationTexId != 0) {
            release()
        }
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, ShaderSources.VERTEX_SHADER_QUAD)
        val fragmentShader = try {
            compileShader(
                GLES30.GL_FRAGMENT_SHADER,
                ShaderSources.buildFragmentShader(isExternalOes)
            )
        } catch (err: IllegalStateException) {
            GLES30.glDeleteShader(vertexShader)
            throw err
        }
        programId = GLES30.glCreateProgram()
        if (programId == 0) {
            GLES30.glDeleteShader(vertexShader)
            GLES30.glDeleteShader(fragmentShader)
            error("Failed to create Gekka GLSL program (no active EGL context?).")
        }
        GLES30.glAttachShader(programId, vertexShader)
        GLES30.glAttachShader(programId, fragmentShader)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        if (linkStatus[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            GLES30.glDeleteProgram(programId)
            programId = 0
            error("Failed to link Gekka GLSL program: $log")
        }

        uTexMatrixLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TEX_MATRIX)
        uInputTexLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.INPUT_TEX)
        uLutTexLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.LUT_TEX)
        uHasLutLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HAS_LUT)
        uLutSizeLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.LUT_SIZE)
        uLutDomainMinLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.LUT_DOMAIN_MIN)
        uLutDomainMaxLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.LUT_DOMAIN_MAX)
        uIntensityLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.INTENSITY)
        uExposureLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.EXPOSURE)
        uContrastLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.CONTRAST)
        uHighlightsLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HIGHLIGHTS)
        uShadowsLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.SHADOWS)
        uWarmthLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.WARMTH)
        uTintLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TINT)
        uSaturationLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.SATURATION)
        uVibranceLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.VIBRANCE)
        uClarityLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.CLARITY)
        uGrainLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.GRAIN)
        uGrainChromaLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.GRAIN_CHROMA)
        uHalationLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HALATION)
        uHalationTintLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HALATION_TINT)
        uHasHalationTexLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HAS_HALATION_TEX)
        uHalationTexLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HALATION_TEX)
        uVignetteLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.VIGNETTE)
        uFadeBlackLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.FADE_BLACK)
        uTimeSecLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TIME_SEC)
        uTexelSizeLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TEXEL_SIZE)
        uViewportAspectLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.VIEWPORT_ASPECT)
        uBlurAmountLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.BLUR_AMOUNT)
        uHighlightRollOffLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HIGHLIGHT_ROLLOFF)
        uSkinProtectionLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.SKIN_PROTECTION)
        uChromaticAberrationLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.CHROMATIC_ABERRATION)
        dummyLutTexId = createDummy3dTexture()
        dummyHalationTexId = createDummy2dTexture()

        // Bind distinct texture units immediately so samplerExternalOES/sampler2D (unit 0),
        // sampler3D (unit 1), and halation sampler2D (unit 2) can NEVER collide (0x502).
        GLES30.glUseProgram(programId)
        GLES30.glUniform1i(uInputTexLoc, 0)
        GLES30.glUniform1i(uLutTexLoc, 1)
        if (uHalationTexLoc >= 0) {
            GLES30.glUniform1i(uHalationTexLoc, 2)
        }
        GLES30.glUseProgram(0)
    }

    fun draw(
        inputTextureId: Int,
        texMatrix: FloatArray,
        grade: ResolvedShaderGrade,
        viewportWidth: Int,
        viewportHeight: Int,
        lutTextureId: Int = 0,
        lutSize: Int = 0,
        lutDomainMin: FloatArray = DEFAULT_MIN,
        lutDomainMax: FloatArray = DEFAULT_MAX,
        timeSec: Float = 0f,
        viewportX: Int = 0,
        viewportY: Int = 0,
        blurAmount: Float = 0f,
        halationTextureId: Int = 0
    ) {
        if (programId == 0) return

        GLES30.glViewport(viewportX, viewportY, viewportWidth.coerceAtLeast(1), viewportHeight.coerceAtLeast(1))
        GLES30.glUseProgram(programId)

        GLES30.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GLES30.glUniform1f(uIntensityLoc, grade.intensity)
        GLES30.glUniform1f(uExposureLoc, grade.exposure)
        GLES30.glUniform1f(uContrastLoc, grade.contrast)
        GLES30.glUniform1f(uHighlightsLoc, grade.highlights)
        GLES30.glUniform1f(uShadowsLoc, grade.shadows)
        GLES30.glUniform1f(uWarmthLoc, grade.warmth)
        GLES30.glUniform1f(uTintLoc, grade.tint)
        GLES30.glUniform1f(uSaturationLoc, grade.saturation)
        GLES30.glUniform1f(uVibranceLoc, grade.vibrance)
        GLES30.glUniform1f(uClarityLoc, grade.clarity)
        GLES30.glUniform1f(uGrainLoc, grade.grain)
        if (uGrainChromaLoc >= 0) {
            GLES30.glUniform1f(uGrainChromaLoc, if (grade.isMonochrome) 0f else COLOR_GRAIN_CHROMA)
        }
        GLES30.glUniform1f(uHalationLoc, grade.halation)
        if (uHalationTintLoc >= 0) {
            GLES30.glUniform3f(
                uHalationTintLoc,
                grade.glowStyle.tintR,
                grade.glowStyle.tintG,
                grade.glowStyle.tintB
            )
        }
        GLES30.glUniform1f(uVignetteLoc, grade.vignette)
        GLES30.glUniform1f(uFadeBlackLoc, grade.fadeBlack)
        GLES30.glUniform1f(uTimeSecLoc, timeSec)
        GLES30.glUniform2f(
            uTexelSizeLoc,
            1f / viewportWidth.coerceAtLeast(1),
            1f / viewportHeight.coerceAtLeast(1)
        )
        if (uViewportAspectLoc >= 0) {
            GLES30.glUniform1f(
                uViewportAspectLoc,
                viewportWidth.coerceAtLeast(1).toFloat() / viewportHeight.coerceAtLeast(1).toFloat()
            )
        }
        if (uBlurAmountLoc >= 0) {
            GLES30.glUniform1f(uBlurAmountLoc, blurAmount.coerceIn(0f, 1f))
        }
        if (uHighlightRollOffLoc >= 0) {
            GLES30.glUniform1f(uHighlightRollOffLoc, grade.highlightRollOff)
        }
        if (uSkinProtectionLoc >= 0) {
            GLES30.glUniform1f(uSkinProtectionLoc, grade.skinProtection)
        }
        if (uChromaticAberrationLoc >= 0) {
            GLES30.glUniform1f(uChromaticAberrationLoc, grade.chromaticAberration)
        }

        val texTarget = if (isExternalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES30.GL_TEXTURE_2D
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(texTarget, inputTextureId)
        GLES30.glUniform1i(uInputTexLoc, 0)

        // Always bind uLutTex to unit 1 (distinct from unit 0) with a valid GL_TEXTURE_3D
        // so strict Adreno/GLES 3.0 drivers never throw GL_INVALID_OPERATION (0x502).
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glUniform1i(uLutTexLoc, 1)
        if (lutTextureId != 0 && lutSize >= 2) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTextureId)
            GLES30.glUniform1i(uHasLutLoc, 1)
            GLES30.glUniform1f(uLutSizeLoc, lutSize.toFloat())
            GLES30.glUniform3fv(uLutDomainMinLoc, 1, lutDomainMin, 0)
            GLES30.glUniform3fv(uLutDomainMaxLoc, 1, lutDomainMax, 0)
        } else {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, dummyLutTexId)
            GLES30.glUniform1i(uHasLutLoc, 0)
            GLES30.glUniform1f(uLutSizeLoc, 0f)
        }
        if (uHalationTexLoc >= 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glUniform1i(uHalationTexLoc, 2)
            if (halationTextureId != 0 && grade.halation > 0.001f) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, halationTextureId)
                GLES30.glUniform1i(uHasHalationTexLoc, 1)
            } else {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, dummyHalationTexId)
                GLES30.glUniform1i(uHasHalationTexLoc, 0)
            }
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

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
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(texTarget, 0)
        GLES30.glUseProgram(0)
    }

    fun release() {
        if (dummyHalationTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(dummyHalationTexId), 0)
            dummyHalationTexId = 0
        }
        if (dummyLutTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(dummyLutTexId), 0)
            dummyLutTexId = 0
        }
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }

    private fun createDummy2dTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        if (texId == 0) {
            Timber.w("GekkaShaderProgram failed to allocate dummy 2D texture")
            return 0
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val pixel = ByteBuffer.allocateDirect(4).apply {
            put(0); put(0); put(0); put(-1)
            position(0)
        }
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            1,
            1,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            pixel
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    private fun createDummy3dTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        if (texId == 0) {
            Timber.w("GekkaShaderProgram failed to allocate dummy 3D texture")
            return 0
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        val pixel = ByteBuffer.allocateDirect(4).apply {
            put(0); put(0); put(0); put(-1)
            position(0)
        }
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            GLES30.GL_RGBA8,
            1,
            1,
            1,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            pixel
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        return texId
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            error("Failed to allocate GLSL shader object ($type).")
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Failed to compile GLSL shader ($type): $log")
        }
        return shader
    }

    companion object {
        private const val COLOR_GRAIN_CHROMA = 0.28f
        private val DEFAULT_MIN = floatArrayOf(0f, 0f, 0f)
        private val DEFAULT_MAX = floatArrayOf(1f, 1f, 1f)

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
