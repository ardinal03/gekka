package com.aex.gekka.engine.shader

import android.content.Context
import android.opengl.GLES30
import android.opengl.Matrix
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Media3 [GlEffect] wrapping Gekka's single-source GLSL ES 3.00 [ShaderSources] + [HalationBloomPass]
 * so exported/trimmed videos match the live viewfinder and still Editor pixel-for-pixel.
 */
@UnstableApi
class GekkaMedia3GlEffect(
    private val grade: ResolvedShaderGrade,
    private val lutData: CubeLutData?
) : GlEffect {

    override fun toGlShaderProgram(
        context: Context,
        useHdr: Boolean
    ): GlShaderProgram = GekkaMedia3ShaderProgram(
        useHdr = useHdr,
        grade = grade,
        lutData = lutData
    )

    companion object {
        fun createEffect(
            grade: ResolvedShaderGrade,
            lutData: CubeLutData?
        ): androidx.media3.common.Effect = GekkaMedia3GlEffect(grade, lutData)
    }
}

@UnstableApi
internal class GekkaMedia3ShaderProgram(
    useHdr: Boolean,
    private val grade: ResolvedShaderGrade,
    private val lutData: CubeLutData?
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private val program = GekkaShaderProgram(isExternalOes = false)
    private val halationPass = HalationBloomPass(isExternalOes = false)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var compiled = false
    private var lutTexId = 0
    private var configuredWidth = 1
    private var configuredHeight = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        configuredWidth = inputWidth.coerceAtLeast(1)
        configuredHeight = inputHeight.coerceAtLeast(1)
        return Size(configuredWidth, configuredHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            ensureCompiled()
            val boundFbo = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, boundFbo, 0)
            val restoreFboId = boundFbo[0]

            val halationTexId = if (grade.halation > 0.001f) {
                halationPass.render(
                    inputTextureId = inputTexId,
                    texMatrix = identityMatrix,
                    viewportWidth = configuredWidth,
                    viewportHeight = configuredHeight,
                    restoreFboId = restoreFboId
                )
            } else {
                0
            }

            val timeSec = (presentationTimeUs.coerceAtLeast(0L) / 1_000_000.0).toFloat()
            program.draw(
                inputTextureId = inputTexId,
                texMatrix = identityMatrix,
                grade = grade,
                viewportWidth = configuredWidth,
                viewportHeight = configuredHeight,
                lutTextureId = lutTexId,
                lutSize = if (lutTexId != 0) lutData?.size ?: 0 else 0,
                lutDomainMin = lutData?.domainMin ?: DEFAULT_DOMAIN_MIN,
                lutDomainMax = lutData?.domainMax ?: DEFAULT_DOMAIN_MAX,
                timeSec = timeSec,
                halationTextureId = halationTexId
            )
        } catch (e: IllegalStateException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        LutTextureLoader.deleteTexture(lutTexId)
        lutTexId = 0
        halationPass.release()
        program.release()
        compiled = false
    }

    private fun ensureCompiled() {
        if (compiled) return
        program.compile()
        if (grade.halation > 0.001f) {
            halationPass.compile()
        }
        val lut = lutData
        if (lut != null) {
            lutTexId = LutTextureLoader.upload3dLut(lut)
        }
        compiled = true
    }

    private companion object {
        val DEFAULT_DOMAIN_MIN = floatArrayOf(0f, 0f, 0f)
        val DEFAULT_DOMAIN_MAX = floatArrayOf(1f, 1f, 1f)
    }
}
