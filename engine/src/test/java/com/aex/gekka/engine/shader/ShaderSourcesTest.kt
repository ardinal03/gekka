package com.aex.gekka.engine.shader

import com.aex.gekka.domain.model.GekkaConstants.ShaderUniforms
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderSourcesTest {

    @Test
    fun `OES and 2D fragment shaders share identical grading uniforms, half-texel 3D LUT, and screenUv vignette`() {
        val oesShader = ShaderSources.buildFragmentShader(isExternalOes = true)
        val bitmapShader = ShaderSources.buildFragmentShader(isExternalOes = false)

        assertTrue(ShaderSources.VERTEX_SHADER_QUAD.contains("out vec2 vScreenUv;"))
        assertTrue(oesShader.contains("#version 300 es"))
        assertTrue(oesShader.contains("#extension GL_OES_EGL_image_external_essl3 : require"))
        assertTrue(oesShader.contains("uniform samplerExternalOES uInputTex;"))
        assertTrue(oesShader.contains("in vec2 vScreenUv;"))

        assertTrue(bitmapShader.contains("#version 300 es"))
        assertFalse(bitmapShader.contains("GL_OES_EGL_image_external_essl3"))
        assertTrue(bitmapShader.contains("uniform sampler2D uInputTex;"))
        assertTrue(bitmapShader.contains("in vec2 vScreenUv;"))

        val requiredUniforms = listOf(
            ShaderUniforms.INTENSITY, ShaderUniforms.EXPOSURE, ShaderUniforms.CONTRAST,
            ShaderUniforms.HIGHLIGHTS, ShaderUniforms.SHADOWS, ShaderUniforms.WARMTH,
            ShaderUniforms.TINT, ShaderUniforms.SATURATION, ShaderUniforms.VIBRANCE,
            ShaderUniforms.CLARITY, ShaderUniforms.GRAIN, ShaderUniforms.GRAIN_CHROMA,
            ShaderUniforms.HALATION, ShaderUniforms.HALATION_TINT,
            ShaderUniforms.HAS_HALATION_TEX, ShaderUniforms.HALATION_TEX,
            ShaderUniforms.VIGNETTE, ShaderUniforms.FADE_BLACK,
            ShaderUniforms.HAS_LUT, ShaderUniforms.LUT_SIZE, ShaderUniforms.LUT_DOMAIN_MIN,
            ShaderUniforms.LUT_DOMAIN_MAX, ShaderUniforms.LUT_TEX, ShaderUniforms.TIME_SEC,
            ShaderUniforms.TEXEL_SIZE, ShaderUniforms.VIEWPORT_ASPECT,
            ShaderUniforms.HIGHLIGHT_ROLLOFF, ShaderUniforms.SKIN_PROTECTION,
            ShaderUniforms.CHROMATIC_ABERRATION
        )
        requiredUniforms.forEach { uniform ->
            assertTrue("OES missing $uniform", oesShader.contains(uniform))
            assertTrue("2D missing $uniform", bitmapShader.contains(uniform))
        }
        assertTrue(oesShader.contains("skinToneMask("))
        assertTrue(bitmapShader.contains("skinToneMask("))
        assertTrue(oesShader.contains("0.5 / uLutSize"))
        assertTrue(bitmapShader.contains("0.5 / uLutSize"))
        assertTrue(oesShader.contains("valueNoise("))
        assertTrue(bitmapShader.contains("valueNoise("))

        // Multi-pass Halation extract & separable blur shaders stay synchronized
        val extractOes = ShaderSources.buildHalationExtractShader(isExternalOes = true)
        val extract2d = ShaderSources.buildHalationExtractShader(isExternalOes = false)
        assertTrue(extractOes.contains("samplerExternalOES uInputTex"))
        assertTrue(extract2d.contains("sampler2D uInputTex"))
        assertTrue(ShaderSources.HALATION_BLUR_FRAGMENT_SHADER.contains(ShaderUniforms.BLUR_DIRECTION))

        val [bw, bh] = HalationBloomPass.computeBloomSize(4000, 3000)
        assertTrue(bw in 48..256 && bh in 48..256)
    }
}
