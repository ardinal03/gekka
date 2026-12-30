package com.aex.gekka.engine.shader

import android.opengl.GLES11Ext
import android.opengl.GLES30
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Live OpenGL ES 3.2 renderer for Camera2 OES SurfaceTexture viewfinder & secondary MediaCodec surface.
 */
class PresetGlRenderer {
    private val oesProgram = GekkaShaderProgram(isExternalOes = true)
    private val halationPass = HalationBloomPass(isExternalOes = true)
    private var oesTextureId: Int = 0
    private var lutTextureId: Int = 0
    private var lutSize: Int = 0
    private var lutDomainMin = floatArrayOf(0f, 0f, 0f)
    private var lutDomainMax = floatArrayOf(1f, 1f, 1f)

    fun onGlContextCreated(): Int {
        // Previous EGL context (if any) is already destroyed; zero stale handles without glDelete*
        oesProgram.onContextLost()
        halationPass.onContextLost()
        oesTextureId = 0
        lutTextureId = 0
        lutSize = 0
        oesProgram.compile()
        halationPass.compile()
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        oesTextureId = textures[0]
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        return oesTextureId
    }

    fun setActiveLut(lutData: CubeLutData?) {
        LutTextureLoader.deleteTexture(lutTextureId)
        lutTextureId = 0
        lutSize = 0
        if (lutData != null) {
            val uploadedId = LutTextureLoader.upload3dLut(lutData)
            if (uploadedId != 0) {
                lutTextureId = uploadedId
                lutSize = lutData.size
                lutDomainMin = lutData.domainMin.copyOf()
                lutDomainMax = lutData.domainMax.copyOf()
            }
        }
    }

    fun drawFrame(
        texMatrix: FloatArray,
        grade: ResolvedShaderGrade,
        viewportWidth: Int,
        viewportHeight: Int,
        timeSec: Float,
        viewportX: Int = 0,
        viewportY: Int = 0,
        blurAmount: Float = 0f
    ) {
        if (oesTextureId == 0) return
        val halationTexId = if (grade.halation > 0.001f && blurAmount <= 0.001f) {
            halationPass.render(
                inputTextureId = oesTextureId,
                texMatrix = texMatrix,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                restoreFboId = 0
            )
        } else {
            0
        }
        oesProgram.draw(
            inputTextureId = oesTextureId,
            texMatrix = texMatrix,
            grade = grade,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            lutTextureId = lutTextureId,
            lutSize = lutSize,
            lutDomainMin = lutDomainMin,
            lutDomainMax = lutDomainMax,
            timeSec = timeSec,
            viewportX = viewportX,
            viewportY = viewportY,
            blurAmount = blurAmount,
            halationTextureId = halationTexId
        )
    }

    fun release() {
        LutTextureLoader.deleteTexture(lutTextureId)
        lutTextureId = 0
        lutSize = 0
        if (oesTextureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
            oesTextureId = 0
        }
        halationPass.release()
        oesProgram.release()
    }
}
