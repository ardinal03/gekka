package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.model.PresetTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BuiltInPresetsTest {

    @Test
    fun `contains 17 unique curated presets across 3 tabs with 5 daily picks and valid metadata`() {
        val presets = BuiltInPresets.ALL
        assertEquals(17, presets.size)
        assertEquals(presets.size, presets.map { it.id }.distinct().size)

        assertEquals(7, presets.count { it.category == PresetCategory.ANALOG })
        assertEquals(5, presets.count { it.category == PresetCategory.CCD_2000S })
        assertEquals(5, presets.count { it.category == PresetCategory.MODERN })
        assertEquals(5, BuiltInPresets.DAILY_PICKS.size)

        presets.forEach { preset ->
            assertTrue(preset.id.isNotBlank())
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.taglineId.isNotBlank())
            assertTrue(preset.isBuiltIn)
            assertEquals(ExtensionMode.AUTO, preset.hardware.preferredExtension)
            assertEquals(false, preset.defaultOpticalFx.dateStampEnabled)
            val lutPath = preset.lutAssetPath
            assertNotNull("Built-in preset ${preset.id} must bind a bundled 3D LUT", lutPath)
            assertTrue(lutPath!!.startsWith("asset://luts/"))
            assertTrue(lutPath.endsWith("${preset.id}.cube"))
        }
    }

    @Test
    fun `findById locates v3 presets and migrates all 12 legacy preset IDs`() {
        assertNotNull(BuiltInPresets.findById("gold_200"))
        assertNotNull(BuiltInPresets.findById("cine_800t"))
        assertNotNull(BuiltInPresets.findById("cyber_2004"))
        assertNotNull(BuiltInPresets.findById("cinema_2383"))
        assertNotNull(BuiltInPresets.findById("docu_neutral"))

        // Legacy 12 -> 17 migration
        assertEquals(BuiltInPresets.DOCU_NEUTRAL.id, BuiltInPresets.findById("leica_natural")?.id)
        assertEquals(BuiltInPresets.CINE_800T.id, BuiltInPresets.findById("kyoto_night")?.id)
        assertEquals(BuiltInPresets.DSLR_CLASSIC.id, BuiltInPresets.findById("soft_portrait")?.id)
        assertEquals(BuiltInPresets.NEON_NIGHT.id, BuiltInPresets.findById("concert_5x")?.id)
        assertEquals(BuiltInPresets.TRIX_400_BW.id, BuiltInPresets.findById("noir_bw")?.id)

        // Monochrome stocks stay strictly desaturated
        assertEquals(0f, BuiltInPresets.HP5_400_BW.grade.saturation, 0.001f)
        assertEquals(0f, BuiltInPresets.TRIX_400_BW.grade.saturation, 0.001f)
        assertEquals(0f, BuiltInPresets.LEICA_MONO_BW.grade.saturation, 0.001f)

        // Curated auto-pairing defaults (Date Stamp strictly opt-in via Settings)
        assertTrue(BuiltInPresets.EDITORIAL_MATTE.defaultOpticalFx.glowEnabled)
        assertEquals(false, BuiltInPresets.CYBER_2004.defaultOpticalFx.dateStampEnabled)
        assertEquals(GrainLevel.COARSE, BuiltInPresets.TRIX_400_BW.defaultOpticalFx.grain)
    }

    @Test
    fun `PresetTab visibleTabs omits CUSTOM when only built-ins exist and DateStampFormatter formats YY MM DD`() {
        val tabs = PresetTab.visibleTabs(BuiltInPresets.ALL)
        assertEquals(listOf(PresetTab.DAILY_PICKS, PresetTab.ANALOG, PresetTab.CCD_2000S, PresetTab.MODERN), tabs)
        assertEquals(5, PresetTab.DAILY_PICKS.filterPresets(BuiltInPresets.ALL).size)

        val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 28, 12, 0, 0) }
        assertEquals("'26 12 28", DateStampFormatter.format(cal.timeInMillis))
    }

    @Test
    fun `v3_4 optical calibration enforces filmic roll-off, B&W neutrality, and vintage-only corner CA`() {
        val original = SliderMapper.resolveGrade(com.aex.gekka.domain.model.CameraPreset.ORIGINAL)
        assertEquals(0f, original.highlightRollOff, 0.0001f)
        assertEquals(0f, original.skinProtection, 0.0001f)
        assertEquals(0f, original.chromaticAberration, 0.0001f)

        BuiltInPresets.ALL.forEach { preset ->
            val resolved = SliderMapper.resolveGrade(preset)
            assertTrue("${preset.id} should have filmic highlight roll-off", resolved.highlightRollOff > 0.25f)
            if (resolved.isMonochrome) {
                assertEquals("${preset.id} B&W must have 0 skinProtection", 0f, resolved.skinProtection, 0.0001f)
                assertEquals("${preset.id} B&W must have 0 chromaticAberration", 0f, resolved.chromaticAberration, 0.0001f)
            } else {
                assertTrue("${preset.id} color stock should protect skin tones", resolved.skinProtection > 0.15f)
                if (preset.category == PresetCategory.MODERN) {
                    assertEquals("${preset.id} MODERN must stay zero-CA", 0f, resolved.chromaticAberration, 0.0001f)
                } else {
                    assertTrue("${preset.id} vintage stock should apply subtle corner CA", resolved.chromaticAberration in 0.0008f..0.0025f)
                }
            }
        }
    }
}
