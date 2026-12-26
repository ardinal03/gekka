package com.aex.noctis.engine.shader

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import androidx.core.graphics.createBitmap
import com.aex.noctis.domain.model.NoctisConstants.ShaderUniforms
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.CubeLutData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Uploads parsed [CubeLutData] into an OpenGL ES 3.0/3.2 GL_TEXTURE_3D with linear filtering.
 */
object LutTextureLoader {

    fun upload3dLut(lut: CubeLutData): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        val texId = textures[0]
        if (texId == 0) return 0

        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)

        val byteBuffer = ByteBuffer.allocateDirect(lut.rgbData.size)
        for (value in lut.rgbData) {
            val byteVal = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            byteBuffer.put(byteVal.toByte())
        }
        byteBuffer.position(0)

        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            GLES30.GL_RGB8,
            lut.size,
            lut.size,
            lut.size,
            0,
            GLES30.GL_RGB,
            GLES30.GL_UNSIGNED_BYTE,
            byteBuffer
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        return texId
    }

    fun deleteTexture(texId: Int) {
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
        }
    }
}

/**
 * Compiled GLSL shader program wrapping Noctis's shared grading uniforms & fullscreen quad geometry.
 */
class NoctisShaderProgram(private val isExternalOes: Boolean) {

    private var programId: Int = 0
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
    private var uHalationLoc = -1
    private var uVignetteLoc = -1
    private var uFadeBlackLoc = -1
    private var uTimeSecLoc = -1
    private var uTexelSizeLoc = -1

    fun compile() {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, ShaderSources.VERTEX_SHADER_QUAD)
        val fragmentShader = compileShader(
            GLES30.GL_FRAGMENT_SHADER,
            ShaderSources.buildFragmentShader(isExternalOes)
        )
        programId = GLES30.glCreateProgram()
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
            error("Failed to link Noctis GLSL program: $log")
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
        uHalationLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.HALATION)
        uVignetteLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.VIGNETTE)
        uFadeBlackLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.FADE_BLACK)
        uTimeSecLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TIME_SEC)
        uTexelSizeLoc = GLES30.glGetUniformLocation(programId, ShaderUniforms.TEXEL_SIZE)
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
        timeSec: Float = 0f
    ) {
        if (programId == 0) return

        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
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
        GLES30.glUniform1f(uHalationLoc, grade.halation)
        GLES30.glUniform1f(uVignetteLoc, grade.vignette)
        GLES30.glUniform1f(uFadeBlackLoc, grade.fadeBlack)
        GLES30.glUniform1f(uTimeSecLoc, timeSec)
        GLES30.glUniform2f(
            uTexelSizeLoc,
            1f / viewportWidth.coerceAtLeast(1),
            1f / viewportHeight.coerceAtLeast(1)
        )

        val texTarget = if (isExternalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES30.GL_TEXTURE_2D
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(texTarget, inputTextureId)
        GLES30.glUniform1i(uInputTexLoc, 0)

        if (lutTextureId != 0 && lutSize >= 2) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTextureId)
            GLES30.glUniform1i(uLutTexLoc, 1)
            GLES30.glUniform1i(uHasLutLoc, 1)
            GLES30.glUniform1f(uLutSizeLoc, lutSize.toFloat())
            GLES30.glUniform3fv(uLutDomainMinLoc, 1, lutDomainMin, 0)
            GLES30.glUniform3fv(uLutDomainMaxLoc, 1, lutDomainMax, 0)
        } else {
            GLES30.glUniform1i(uHasLutLoc, 0)
            GLES30.glUniform1f(uLutSizeLoc, 0f)
        }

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
        GLES30.glBindTexture(texTarget, 0)
        if (lutTextureId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        }
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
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
        private val DEFAULT_MIN = floatArrayOf(0f, 0f, 0f)
        private val DEFAULT_MAX = floatArrayOf(1f, 1f, 1f)

        private fun createQuadBuffer(): FloatBuffer {
            val vertices = floatArrayOf(
                // x, y, u, v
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

/**
 * Live OpenGL ES 3.2 renderer for Camera2 OES SurfaceTexture viewfinder & secondary MediaCodec surface.
 */
class PresetGlRenderer {
    private val oesProgram = NoctisShaderProgram(isExternalOes = true)
    private var oesTextureId: Int = 0
    private var lutTextureId: Int = 0
    private var lutSize: Int = 0
    private var lutDomainMin = floatArrayOf(0f, 0f, 0f)
    private var lutDomainMax = floatArrayOf(1f, 1f, 1f)

    fun onGlContextCreated(): Int {
        oesProgram.compile()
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
            lutTextureId = LutTextureLoader.upload3dLut(lutData)
            lutSize = lutData.size
            lutDomainMin = lutData.domainMin.copyOf()
            lutDomainMax = lutData.domainMax.copyOf()
        }
    }

    fun drawFrame(
        texMatrix: FloatArray,
        grade: ResolvedShaderGrade,
        viewportWidth: Int,
        viewportHeight: Int,
        timeSec: Float
    ) {
        if (oesTextureId == 0) return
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
            timeSec = timeSec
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
        oesProgram.release()
    }
}

/**
 * Headless EGL14 offscreen OpenGL ES 3.2 processor for still photos and Gallery Re-Preset Editor.
 * Executes the exact same [NoctisShaderProgram] math as the live viewfinder with strict EGL/GL validation.
 */
class OffscreenBitmapProcessor {

    fun render(
        source: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData? = null
    ): Bitmap {
        require(!source.isRecycled) { "Cannot grade a recycled source bitmap." }
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "EGL display is unavailable." }

        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) {
            "Failed to initialize EGL14 display."
        }

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        val program = NoctisShaderProgram(isExternalOes = false)
        var srcTexId = 0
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

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) {
                "Failed to allocate ${width}x${height} EGL pbuffer surface (err=0x${EGL14.eglGetError().toString(16)})."
            }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
                "Failed to bind offscreen EGLContext (err=0x${EGL14.eglGetError().toString(16)})."
            }

            val maxTexSize = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexSize, 0)
            check(maxTexSize[0] <= 0 || (width <= maxTexSize[0] && height <= maxTexSize[0])) {
                "Bitmap ${width}x${height} exceeds GPU GL_MAX_TEXTURE_SIZE (${maxTexSize[0]})."
            }

            program.compile()

            val textures = IntArray(1)
            GLES30.glGenTextures(1, textures, 0)
            srcTexId = textures[0]
            check(srcTexId != 0) { "Failed to allocate GL input texture." }

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, source, 0)

            if (lutData != null) {
                lutTexId = LutTextureLoader.upload3dLut(lutData)
            }

            // GLUtils.texImage2D uploads Bitmap row 0 at v=0, and glReadPixels reads framebuffer row 0
            // (y=-1, mapped to v=0) into Bitmap row 0 — identity matrix keeps upright orientation.
            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            program.draw(
                inputTextureId = srcTexId,
                texMatrix = identity,
                grade = grade,
                viewportWidth = width,
                viewportHeight = height,
                lutTextureId = lutTexId,
                lutSize = lutData?.size ?: 0,
                lutDomainMin = lutData?.domainMin ?: floatArrayOf(0f, 0f, 0f),
                lutDomainMax = lutData?.domainMax ?: floatArrayOf(1f, 1f, 1f),
                timeSec = 0.42f
            )
            GLES30.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer)
            pixelBuffer.rewind()

            val output = createBitmap(width, height, Bitmap.Config.ARGB_8888)
            output.copyPixelsFromBuffer(pixelBuffer)
            return output
        } finally {
            LutTextureLoader.deleteTexture(lutTexId)
            if (srcTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(srcTexId), 0)
            program.release()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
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
