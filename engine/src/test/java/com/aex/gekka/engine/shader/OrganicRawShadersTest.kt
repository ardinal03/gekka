package com.aex.gekka.engine.shader

import org.junit.Assert.assertTrue
import org.junit.Test

class OrganicRawShadersTest {

    @Test
    fun `all organic raw shaders declare GLSL ES 300 and required uniforms`() {
        assertTrue(OrganicRawShaders.FULLSCREEN_VERTEX_SHADER.contains("#version 300 es"))

        val merge = OrganicRawShaders.RAW_MERGE_FRAGMENT_SHADER
        assertTrue(merge.contains("#version 300 es"))
        assertTrue(merge.contains("uRefBayer"))
        assertTrue(merge.contains("uFrameBayer"))
        assertTrue(merge.contains("uAccumTex"))

        val develop = OrganicRawShaders.RAW_DEVELOP_FRAGMENT_SHADER
        assertTrue(develop.contains("#version 300 es"))
        assertTrue(develop.contains("uBayerTex"))
        assertTrue(develop.contains("uLscTex"))
        assertTrue(develop.contains("uBlackLevel"))
        assertTrue(develop.contains("uWhiteLevel"))
        assertTrue(develop.contains("uCfaPattern"))
        assertTrue(develop.contains("uWbGains"))
        assertTrue(develop.contains("uColorMatrix"))
        assertTrue(develop.contains("uZoomCropFactor"))

        val denoise = OrganicRawShaders.CHROMA_DENOISE_FRAGMENT_SHADER
        assertTrue(denoise.contains("#version 300 es"))
        assertTrue(denoise.contains("uDevelopedTex"))
    }
}
