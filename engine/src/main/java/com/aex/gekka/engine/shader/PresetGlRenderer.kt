package com.aex.gekka.engine.shader

import android.opengl.GLES11Ext
import android.opengl.GLES30
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper

/**
 * Live OpenGL ES 3.2 renderer for Camera2 OES SurfaceTexture viewfinder & secondary MediaCodec surface.
 */
internal class PresetGlRenderer {
    private val oesProgram = GekkaShaderProgram(isExternalOes = true)
    private val halationPass = HalationBloomPass(isExternalOes = true)
    private val recordingHalationPass = HalationBloomPass(isExternalOes = true)
    private var oesTextureId: Int = 0
    private var lutTextureId: Int = 0
    private var lutSize: Int = 0
    private var lutDomainMin = floatArrayOf(0f, 0f, 0f)
    private var lutDomainMax = floatArrayOf(1f, 1f, 1f)

    fun onGlContextCreated(): Int {
        // Previous EGL context (if any) is already destroyed; zero stale handles without glDelete*
        oesProgram.onContextLost()
        halationPass.onContextLost()
        recordingHalationPass.onContextLost()
        oesTextureId = 0
        lutTextureId = 0
        lutSize = 0
        oesProgram.compile()
        halationPass.compile()
        recordingHalationPass.compile()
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
        blurAmount: Float = 0f,
        restoreFboId: Int = 0,
        useRecordingHalationPass: Boolean = false
    ) {
        if (oesTextureId == 0) return
        val activeHalationPass = if (useRecordingHalationPass) recordingHalationPass else halationPass
        val halationTexId = if (grade.halation > 0.001f && blurAmount <= 0.001f) {
            activeHalationPass.render(
                inputTextureId = oesTextureId,
                texMatrix = texMatrix,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                restoreFboId = restoreFboId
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

    /**
     * Renders an ungraded identity pass of the current OES camera texture into the caller's bound
     * FBO (used for 1-shot preset card live thumbnail snapshots without double-grading).
     */
    fun drawNeutralFrame(
        texMatrix: FloatArray,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        if (oesTextureId == 0) return
        oesProgram.draw(
            inputTextureId = oesTextureId,
            texMatrix = texMatrix,
            grade = NEUTRAL_IDENTITY_GRADE,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            lutTextureId = 0,
            lutSize = 0,
            lutDomainMin = DEFAULT_DOMAIN_MIN,
            lutDomainMax = DEFAULT_DOMAIN_MAX,
            timeSec = 0f,
            viewportX = 0,
            viewportY = 0,
            blurAmount = 0f,
            halationTextureId = 0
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
        recordingHalationPass.release()
        oesProgram.release()
    }

    companion object {
        private val NEUTRAL_IDENTITY_GRADE = SliderMapper.resolveGrade(
            preset = CameraPreset.ORIGINAL,
            tweak = SimpleTweak.DEFAULT,
            opticalFx = OpticalFxState.OFF
        ).copy(intensity = 0f)
        private val DEFAULT_DOMAIN_MIN = floatArrayOf(0f, 0f, 0f)
        private val DEFAULT_DOMAIN_MAX = floatArrayOf(1f, 1f, 1f)
    }
}
