package com.aex.gekka.data.local

import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.GekkaConstants.Lut
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutParseException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

class LocalPresetStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists favorites, kotlinx serialization custom presets, and async Jetpack DataStore settings across reloads`() =
        runTest {
            val dir = tempFolder.newFolder("gekka_store")
            val dsFile = File(dir, "gekka_settings.preferences_pb")
            val sharedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = GekkaSettingsDataStore.createForFile(dsFile, sharedScope)

            try {
                val repo = LocalPresetRepository(
                    rootDir = dir,
                    settingsDataStore = dataStore,
                    ioScope = sharedScope
                )
                repo.awaitSettingsSync()

                assertEquals(BuiltInPresets.ALL.size, repo.presets.value.size)
                assertFalse(repo.settings.value.proModeEnabled)
                assertFalse(repo.settings.value.cameraSoundEnabled)
                assertTrue(repo.settings.value.videoStabilizationEnabled)
                assertFalse(repo.settings.value.signatureFrame.enabled)

                repo.toggleFavorite(BuiltInPresets.LEICA_MONO_BW.id)
                val saved = repo.saveCustomPresetWithFx(
                    name = "Senja Jakarta",
                    taglineId = "Hangat sore hari",
                    grade = ColorGradeParams(
                        warmth = 0.3f,
                        contrast = 1.1f,
                        highlightRollOff = 0.55f,
                        skinProtection = 0.40f,
                        chromaticAberration = 0.0012f
                    ),
                    defaultOpticalFx = OpticalFxState(
                        grain = GrainLevel.COARSE,
                        glowEnabled = true,
                        dateStampEnabled = false
                    )
                )
                repo.updateSettings {
                    it.copy(
                        proModeEnabled = true,
                        cameraSoundEnabled = true,
                        videoStabilizationEnabled = false,
                        signatureFrame = SignatureFrameConfig(
                            enabled = true,
                            style = SignatureFrameStyle.MATTE_BLACK
                        ),
                        videoQuality = VideoQualityOption.UHD_4K_60
                    )
                }
                repo.awaitSettingsSync()

                val reloaded = LocalPresetRepository(
                    rootDir = dir,
                    settingsDataStore = dataStore,
                    ioScope = sharedScope
                )
                reloaded.awaitSettingsSync()

                assertTrue(reloaded.presets.value.first { it.id == BuiltInPresets.LEICA_MONO_BW.id }.isFavorite)
                val reloadedCustom = reloaded.presets.value.firstOrNull { it.id == saved.id }
                assertNotNull(reloadedCustom)
                assertEquals("Senja Jakarta", reloadedCustom?.name)
                assertEquals(0.3f, reloadedCustom?.grade?.warmth ?: 0f, 0.001f)
                assertEquals(0.55f, reloadedCustom?.grade?.highlightRollOff ?: 0f, 0.001f)
                assertEquals(0.40f, reloadedCustom?.grade?.skinProtection ?: 0f, 0.001f)
                assertEquals(0.0012f, reloadedCustom?.grade?.chromaticAberration ?: 0f, 0.0001f)
                assertEquals(GrainLevel.COARSE, reloadedCustom?.defaultOpticalFx?.grain)
                assertTrue(reloadedCustom?.defaultOpticalFx?.glowEnabled == true)
                assertTrue(reloaded.settings.value.proModeEnabled)
                assertTrue(reloaded.settings.value.cameraSoundEnabled)
                assertFalse(reloaded.settings.value.videoStabilizationEnabled)
                assertTrue(reloaded.settings.value.signatureFrame.enabled)
                assertEquals(SignatureFrameStyle.MATTE_BLACK, reloaded.settings.value.signatureFrame.style)
                assertEquals(VideoQualityOption.UHD_4K_60, reloaded.settings.value.videoQuality)

                assertTrue(reloaded.renameCustomPreset(saved.id, "Senja Baru"))
                assertEquals("Senja Baru", reloaded.presets.value.first { it.id == saved.id }.name)
                assertTrue(reloaded.deleteCustomPreset(saved.id))
                assertEquals(BuiltInPresets.ALL.size, reloaded.presets.value.size)
            } finally {
                sharedScope.cancel()
            }
        }

    @Test
    fun `recovers cleanly with default favorites when catalog JSON on disk is corrupted`() = runTest {
        val dir = tempFolder.newFolder("gekka_corrupt")
        File(dir, Storage.PRESET_CATALOG_FILE).writeText("{ corrupted_json !!!", Charsets.UTF_8)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "corrupt_ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            repo.awaitSettingsSync()
            assertEquals(BuiltInPresets.ALL.size, repo.presets.value.size)
            assertTrue(repo.presets.value.first { it.id == BuiltInPresets.DOCU_NEUTRAL.id }.isFavorite)
        } finally {
            scope.cancel()
        }
    }

    @Test(expected = CubeLutParseException::class)
    fun `blocks oversized LUT stream to prevent OutOfMemoryError`() = runTest {
        val dir = tempFolder.newFolder("gekka_oom")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "oom_ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            val oversizedStream = object : InputStream() {
                private var remaining = Lut.MAX_FILE_BYTES + 4096L
                override fun read(): Int = if (remaining-- > 0) '#'.code else -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (remaining <= 0) return -1
                    val count = minOf(len.toLong(), remaining).toInt()
                    b.fill('#'.code.toByte(), off, off + count)
                    remaining -= count
                    return count
                }
            }
            repo.importCubeLutAsPreset("Giant", oversizedStream)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `imports 3D cube LUT into internal storage and cleans up file on delete`() = runTest {
        val dir = tempFolder.newFolder("gekka_lut")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(
            File(dir, "lut_settings.preferences_pb"),
            scope
        )
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)

            val cubeData = """
                TITLE "Tokyo Teal"
                LUT_3D_SIZE 2
                0.0 0.0 0.0
                1.0 0.0 0.0
                0.0 1.0 0.0
                1.0 1.0 0.0
                0.0 0.0 1.0
                1.0 0.0 1.0
                0.0 1.0 1.0
                1.0 1.0 1.0
            """.trimIndent()

            val imported = repo.importCubeLutAsPreset(
                presetName = null,
                inputStream = ByteArrayInputStream(cubeData.toByteArray())
            )
            assertEquals("Tokyo Teal", imported.name)
            assertNotNull(imported.lutAssetPath)
            val lutFile = File(File(dir, Storage.LUTS_SUBDIR), imported.lutAssetPath!!)
            assertTrue(lutFile.exists())

            val loadedLut = repo.loadLut(imported.lutAssetPath!!)
            assertNotNull(loadedLut)
            assertEquals(2, loadedLut?.size)

            // Derived custom preset sharing the same LUT protects file until last owner is deleted
            val derived = repo.saveCustomPreset(
                name = "Tokyo Teal Soft",
                taglineId = "",
                grade = ColorGradeParams(contrast = 0.95f),
                lutAssetPath = imported.lutAssetPath
            )
            assertTrue(repo.deleteCustomPreset(imported.id))
            assertTrue(lutFile.exists())
            assertTrue(repo.deleteCustomPreset(derived.id))
            assertFalse(lutFile.exists())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `survives schema-drifted JSON with null entries and unknown enums without startup crash`() = runTest {
        val dir = tempFolder.newFolder("gekka_drifted")
        File(dir, Storage.PRESET_CATALOG_FILE).writeText(
            """{"favorites":[null,"leica_natural"],"customPresets":[null,{"id":"c1","name":"Safe","category":"REMOVED_CAT","grade":{"contrast":null},"hardware":{"preferredExtension":"UNKNOWN_EXT"}}]}""",
            Charsets.UTF_8
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "drift_ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            // Ensure async hydration completes before asserting
            repo.toggleFavorite("non_existent_noop")
            assertTrue(repo.presets.value.any { it.id == "c1" && it.name == "Safe" })
            // Legacy favorite "leica_natural" migrates automatically to "docu_neutral"
            assertTrue(repo.presets.value.first { it.id == BuiltInPresets.DOCU_NEUTRAL.id }.isFavorite)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `persists rapid back-to-back updateSettings mutations strictly in FIFO order and preserves defaultLutIntensity`() =
        runTest {
            val dir = tempFolder.newFolder("gekka_fifo")
            val dsFile = File(dir, "fifo_settings.preferences_pb")
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = GekkaSettingsDataStore.createForFile(dsFile, scope)
            try {
                val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
                repo.awaitSettingsSync()

                // Fire 40 rapid sequential writes mutating the same field; last write must win deterministically
                repeat(40) { i ->
                    repo.updateSettings { it.copy(lastSelectedPresetId = "preset_$i") }
                }
                val saved = repo.saveCustomPresetWithFx(
                    name = "Half LUT",
                    taglineId = "",
                    grade = ColorGradeParams(warmth = 0.2f, defaultLutIntensity = 0.35f)
                )
                repo.awaitSettingsSync()

                assertEquals("preset_39", repo.settings.value.lastSelectedPresetId)

                val reloaded = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
                reloaded.awaitSettingsSync()
                assertEquals("preset_39", reloaded.settings.value.lastSelectedPresetId)
                assertEquals(
                    0.35f,
                    reloaded.presets.value.first { it.id == saved.id }.grade.defaultLutIntensity,
                    0.001f
                )
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `loads and caches all 17 bundled 3D film LUT assets and protects bundled paths on custom delete`() = runTest {
        val dir = tempFolder.newFolder("gekka_bundled_luts")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "bundled_ds.preferences_pb"), scope)
        val assetsRoot = File("src/main/assets")
        var openCount = 0
        try {
            val repo = LocalPresetRepository(
                rootDir = dir,
                settingsDataStore = dataStore,
                ioScope = scope,
                bundledLutOpener = { relPath ->
                    openCount++
                    File(assetsRoot, relPath).takeIf { it.isFile }?.inputStream()
                }
            )
            BuiltInPresets.ALL.forEach { preset ->
                val lutPath = preset.lutAssetPath!!
                val lut = repo.loadLut(lutPath)
                assertNotNull("Failed to load bundled LUT $lutPath", lut)
                assertEquals(17, lut!!.size)
                assertEquals(17 * 17 * 17 * 3, lut.rgbData.size)
                if (preset.grade.saturation <= 0.001f) {
                    // Verify monochrome LUT outputs pure neutral R==G==B across every sample
                    for (i in lut.rgbData.indices step 3) {
                        assertEquals(lut.rgbData[i], lut.rgbData[i + 1], 0.0002f)
                        assertEquals(lut.rgbData[i + 1], lut.rgbData[i + 2], 0.0002f)
                    }
                }
            }
            assertEquals(17, openCount)

            // Second lookup hits in-memory cache with zero extra disk opens
            assertNotNull(repo.loadLut(BuiltInPresets.GOLD_200.lutAssetPath!!))
            assertEquals(17, openCount)

            // Custom preset derived from a bundled LUT persists its asset:// path and never deletes the asset
            val derived = repo.saveCustomPreset(
                name = "Gold Custom",
                taglineId = "",
                grade = ColorGradeParams(warmth = 0.15f, glowStyle = BuiltInPresets.GOLD_200.grade.glowStyle),
                lutAssetPath = BuiltInPresets.GOLD_200.lutAssetPath
            )
            val reloaded = LocalPresetRepository(
                rootDir = dir,
                settingsDataStore = dataStore,
                ioScope = scope,
                bundledLutOpener = { relPath -> File(assetsRoot, relPath).takeIf { it.isFile }?.inputStream() }
            )
            reloaded.toggleFavorite("non_existent_noop")
            val reloadedDerived = reloaded.presets.value.first { it.id == derived.id }
            assertEquals(BuiltInPresets.GOLD_200.lutAssetPath, reloadedDerived.lutAssetPath)
            assertEquals(BuiltInPresets.GOLD_200.grade.glowStyle, reloadedDerived.grade.glowStyle)
            assertTrue(reloaded.deleteCustomPreset(derived.id))
            assertTrue(File(assetsRoot, "luts/gold_200.cube").exists())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `kotlinx serialization decodes partial and unknown-key catalog JSON safely`() = runTest {
        val dir = tempFolder.newFolder("gekka_schema_drift")
        val catalogFile = File(dir, Storage.PRESET_CATALOG_FILE)
        catalogFile.writeText(
            """
            {
              "legacyField": 42,
              "favorites": ["${BuiltInPresets.DEFAULT.id}", null, ""],
              "customPresets": [
                {
                  "id": "custom_legacy_1",
                  "name": "Legacy Film",
                  "extraUnknown": true,
                  "grade": { "warmth": 0.25 }
                }
              ]
            }
            """.trimIndent()
        )
        val dsFile = File(dir, "schema_ds.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(dsFile, scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            repo.awaitSettingsSync()
            val loaded = repo.presets.value.firstOrNull { it.id == "custom_legacy_1" }
            assertNotNull(loaded)
            assertEquals("Legacy Film", loaded!!.name)
            assertEquals(0.25f, loaded.grade.warmth, 0.0001f)
            assertTrue(repo.presets.value.first { it.id == BuiltInPresets.DEFAULT.id }.isFavorite)
        } finally {
            scope.cancel()
        }
    }
}
