package com.aex.noctis.engine.shader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderSourcesTest {

    @Test
    fun `OES and 2D fragment shaders share identical grading uniforms and math`() {
        val oesShader = ShaderSources.buildFragmentShader(isExternalOes = true)
        val bitmapShader = ShaderSources.buildFragmentShader(isExternalOes = false)

        assertTrue(oesShader.contains("#version 300 es"))
        assertTrue(oesShader.contains("#extension GL_OES_EGL_image_external_essl3 : require"))
        assertTrue(oesShader.contains("uniform samplerExternalOES uInputTex;"))

        assertTrue(bitmapShader.contains("#version 300 es"))
        assertFalse(bitmapShader.contains("GL_OES_EGL_image_external_essl3"))
        assertTrue(bitmapShader.contains("uniform sampler2D uInputTex;"))

        val requiredUniforms = listOf(
            "uIntensity", "uExposure", "uContrast", "uHighlights", "uShadows",
            "uWarmth", "uTint", "uSaturation", "uVibrance", "uClarity",
            "uGrain", "uHalation", "uVignette", "uFadeBlack",
            "uHasLut", "uLutDomainMin", "uLutDomainMax", "uLutTex", "uTimeSec", "uTexelSize"
        )
        requiredUniforms.forEach { uniform ->
            assertTrue("OES missing $uniform", oesShader.contains(uniform))
            assertTrue("2D missing $uniform", bitmapShader.contains(uniform))
        }
        assertTrue(oesShader.contains("applyPresetGrade("))
        assertTrue(bitmapShader.contains("applyPresetGrade("))
    }
}
