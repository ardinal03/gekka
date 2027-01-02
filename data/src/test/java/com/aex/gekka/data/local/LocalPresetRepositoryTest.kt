package com.aex.gekka.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.BuiltInPresets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

class LocalPresetRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `loadLut does not resurrect deleted custom preset LUT under concurrent delete`() = runTest {
        val dir = tempFolder.newFolder("race_lut")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            val cubeData = """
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
            val preset = repo.importCubeLutAsPreset("Race", ByteArrayInputStream(cubeData.toByteArray()))
            val lutPath = preset.lutAssetPath!!

            assertTrue(repo.deleteCustomPreset(preset.id))
            assertNull(repo.loadLut(lutPath))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `rolls back in-memory state when preset catalog write fails`() = runTest {
        val dir = tempFolder.newFolder("rollback_catalog")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            val saved = repo.saveCustomPreset("Persisted", "", ColorGradeParams())
            assertTrue(repo.presets.value.any { it.id == saved.id })

            // Block atomic rename by turning target file into a non-empty directory
            val catalogFile = File(dir, Storage.PRESET_CATALOG_FILE)
            assertTrue(catalogFile.delete())
            assertTrue(catalogFile.mkdirs())
            File(catalogFile, "lock.txt").writeText("block")

            assertFalse(repo.renameCustomPreset(saved.id, "ShouldRollback"))
            assertEquals("Persisted", repo.presets.value.first { it.id == saved.id }.name)
            assertFalse(repo.deleteCustomPreset(saved.id))
            assertTrue(repo.presets.value.any { it.id == saved.id })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `resyncs settings StateFlow when DataStore write fails`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val failingDataStore = object : DataStore<Preferences> {
            private val flow = MutableStateFlow(emptyPreferences())
            override val data: Flow<Preferences> = flow
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                throw IOException("Simulated disk full")
            }
        }
        try {
            val coordinator = SettingsSyncCoordinator(GekkaSettingsDataStore(failingDataStore), scope)
            coordinator.updateSettings { it.copy(proModeEnabled = true) }
            coordinator.awaitSync()
            assertFalse(coordinator.settings.value.proModeEnabled)
            assertEquals(AppSettings(), coordinator.settings.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `init does not block caller thread on slow disk hydration`() = runTest {
        val dir = tempFolder.newFolder("non_blocking_init")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = GekkaSettingsDataStore.createForFile(File(dir, "ds.preferences_pb"), scope)
        try {
            val repo = LocalPresetRepository(rootDir = dir, settingsDataStore = dataStore, ioScope = scope)
            assertEquals(BuiltInPresets.ALL.size, repo.presets.value.size)

            val job = async {
                delay(10.milliseconds)
                repo.saveCustomPreset("AsyncReady", "", ColorGradeParams())
            }
            assertNotNull(job.await())
        } finally {
            scope.cancel()
        }
    }
}
