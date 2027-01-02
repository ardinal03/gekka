package com.aex.gekka.engine.shader

import android.opengl.GLES30
import com.aex.gekka.domain.preset.CubeLutData
import java.nio.ByteBuffer

/**
 * Uploads parsed [CubeLutData] into an OpenGL ES 3.0/3.2 GL_TEXTURE_3D with linear filtering,
 * bounds validation, unpack alignment restore, and GL error verification.
 */
internal object LutTextureLoader {

    fun upload3dLut(lut: CubeLutData): Int {
        if (lut.size < 2) return 0
        val expectedFloats = lut.size * lut.size * lut.size * 3
        if (lut.rgbData.size != expectedFloats) return 0

        // Drain any pre-existing GL error so our upload check is isolated
        GLES30.glGetError()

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

        val byteBuffer = ByteBuffer.allocateDirect(expectedFloats)
        for (value in lut.rgbData) {
            val safe = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
            val byteVal = (safe * 255f + 0.5f).toInt().coerceIn(0, 255)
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
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)

        if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            deleteTexture(texId)
            return 0
        }
        return texId
    }

    fun deleteTexture(texId: Int) {
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
        }
    }
}
