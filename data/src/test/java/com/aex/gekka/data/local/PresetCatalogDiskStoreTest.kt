package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GlowStyle
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.preset.BuiltInPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PresetCatalogDiskStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writeSnapshot and readSnapshot round-trip custom presets, opticalFx, glowStyle, and favorites`() {
        val dir = tempFolder.newFolder("disk_store_roundtrip")
        val store = PresetCatalogDiskStore(rootDir = dir)
        val custom = CameraPreset(
            id = "custom_01",
            name = "Senja Test",
            taglineId = "Hangat",
            category = PresetCategory.CUSTOM,
            grade = ColorGradeParams(
                warmth = 0.25f,
                defaultLutIntensity = 0.65f,
                glowStyle = GlowStyle.EMULSION_RED
            ),
            defaultOpticalFx = OpticalFxState(
                grain = GrainLevel.SOFT,
                glowEnabled = true,
                dateStampEnabled = false
            ),
            isBuiltIn = false,
            isFavorite = true
        )

        store.writeSnapshot(
            favorites = listOf(BuiltInPresets.GOLD_200.id),
            customPresets = listOf(custom)
        )

        val snapshot = store.readSnapshot()
        assertNotNull(snapshot)
        assertEquals(listOf(BuiltInPresets.GOLD_200.id), snapshot!!.favorites)
        assertEquals(1, snapshot.customPresets.size)
        val loaded = snapshot.customPresets.first()
        assertEquals("custom_01", loaded.id)
        assertEquals("Senja Test", loaded.name)
        assertEquals(0.25f, loaded.grade.warmth, 0.001f)
        assertEquals(0.65f, loaded.grade.defaultLutIntensity, 0.001f)
        assertEquals(GlowStyle.EMULSION_RED, loaded.grade.glowStyle)
        assertEquals(GrainLevel.SOFT, loaded.defaultOpticalFx.grain)
        assertTrue(loaded.defaultOpticalFx.glowEnabled)
    }

    @Test
    fun `readSnapshot returns null and quarantines corrupt or truncated JSON without throwing`() {
        val dir = tempFolder.newFolder("disk_store_corrupt")
        val store = PresetCatalogDiskStore(rootDir = dir)
        val catalogFile = File(dir, Storage.PRESET_CATALOG_FILE)
        val corruptFile = File(dir, "${Storage.PRESET_CATALOG_FILE}.corrupt")
        catalogFile.writeText("{ truncated_json", Charsets.UTF_8)

        assertNull(store.readSnapshot())
        assertTrue(!catalogFile.exists())
        assertTrue(corruptFile.exists())
    }

    @Test
    fun `readSnapshot quarantines oversized catalog JSON over 2 MB`() {
        val dir = tempFolder.newFolder("disk_store_oversize")
        val store = PresetCatalogDiskStore(rootDir = dir)
        val catalogFile = File(dir, Storage.PRESET_CATALOG_FILE)
        val corruptFile = File(dir, "${Storage.PRESET_CATALOG_FILE}.corrupt")
        catalogFile.writeText(" ".repeat(2 * 1024 * 1024 + 64), Charsets.UTF_8)

        assertNull(store.readSnapshot())
        assertTrue(!catalogFile.exists())
        assertTrue(corruptFile.exists())
    }

    @Test
    fun `storeValidatedCubeLut and loadCubeLut stream valid cube files`() {
        val dir = tempFolder.newFolder("disk_store_lut_stream")
        val store = PresetCatalogDiskStore(rootDir = dir)
        val cube = """
            TITLE "Streamed"
            LUT_3D_SIZE 2
            0 0 0
            1 0 0
            0 1 0
            1 1 0
            0 0 1
            1 0 1
            0 1 1
            1 1 1
        """.trimIndent()

        val (parsed, fileName) = store.storeValidatedCubeLut(cube.byteInputStream())
        assertEquals("Streamed", parsed.title)
        val reloaded = store.loadCubeLut(fileName)
        assertNotNull(reloaded)
        assertEquals(2, reloaded?.size)
    }
}
