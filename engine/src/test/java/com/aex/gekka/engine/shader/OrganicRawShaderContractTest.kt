package com.aex.gekka.engine.shader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganicRawShaderContractTest {

    @Test
    fun `RAW_MERGE_FRAGMENT_SHADER avoids undefined pow(0, 2) and uses multiplication`() {
        val src = OrganicRawShaders.RAW_MERGE_FRAGMENT_SHADER
        assertFalse(src.contains("pow(meanDiff"))
        assertTrue(src.contains("diffRatio * diffRatio"))
    }

    @Test
    fun `RAW_DEVELOP_FRAGMENT_SHADER indexes uBlackLevel spatially and fixes GBRG row parity`() {
        val src = OrganicRawShaders.RAW_DEVELOP_FRAGMENT_SHADER
        assertTrue(src.contains("int blIdx = (clamped.x & 1) + 2 * (clamped.y & 1);"))
        assertTrue(src.contains("return my == 0 ? (mx == 0 ? 2 : 3) : (mx == 0 ? 0 : 1);"))
        assertTrue(src.contains("((clamped.y & 1) == 0) ? lsc.g : lsc.b"))
    }
}
