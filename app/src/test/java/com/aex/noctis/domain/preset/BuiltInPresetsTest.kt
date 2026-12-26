package com.aex.noctis.domain.preset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {

    @Test
    fun `contains 12 unique curated presets with valid metadata`() {
        val presets = BuiltInPresets.ALL
        assertEquals(12, presets.size)
        assertEquals(presets.size, presets.map { it.id }.distinct().size)

        presets.forEach { preset ->
            assertTrue(preset.id.isNotBlank())
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.taglineId.isNotBlank())
            assertTrue(preset.isBuiltIn)
        }
    }

    @Test
    fun `findById locates key curated presets`() {
        assertNotNull(BuiltInPresets.findById("leica_natural"))
        assertNotNull(BuiltInPresets.findById("kyoto_night"))
        assertNotNull(BuiltInPresets.findById("concert_5x"))
        assertEquals(0f, BuiltInPresets.NOIR_BW.grade.saturation, 0.001f)
    }
}
