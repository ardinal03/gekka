package com.aex.gekka.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.preset.BuiltInPresets
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GekkaSettingsDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default settings and atomic update emit via Turbine`() = runTest {
        val file = File(tempFolder.newFolder(), "settings.preferences_pb")
        val store = GekkaSettingsDataStore.createForFile(file, scope = backgroundScope)

        store.settingsFlow.test {
            val initial = awaitItem()
            assertEquals(AppSettings(), initial)

            val updated = store.update { current ->
                current.copy(
                    proModeEnabled = true,
                    gridEnabled = true,
                    photoAspectRatio = PhotoAspectRatio.RATIO_9_16,
                    videoQuality = VideoQualityOption.FHD_1080_60,
                    signatureFrame = current.signatureFrame.copy(
                        enabled = true,
                        style = SignatureFrameStyle.POLAROID
                    )
                )
            }
            val emitted = awaitItem()
            assertEquals(updated, emitted)
            assertTrue(emitted.proModeEnabled)
            assertEquals(PhotoAspectRatio.RATIO_9_16, emitted.photoAspectRatio)
            assertEquals(SignatureFrameStyle.POLAROID, emitted.signatureFrame.style)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `migrates legacy shutter sound keys and falls back on unknown enums`() = runTest {
        val file = File(tempFolder.newFolder(), "legacy.preferences_pb")
        val rawDs = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file }
        )
        rawDs.edit { prefs ->
            prefs[booleanPreferencesKey("photo_shutter_sound_enabled")] = true
            prefs[stringPreferencesKey("signature_frame_style")] = "UNKNOWN_STYLE"
            prefs[stringPreferencesKey("video_quality")] = "INVALID_RES"
            prefs[stringPreferencesKey("photo_aspect_ratio")] = "WEIRD_RATIO"
            prefs[stringPreferencesKey("last_selected_preset_id")] = "non_existent_id"
        }

        val store = GekkaSettingsDataStore(rawDs)
        store.settingsFlow.test {
            val decoded = awaitItem()
            assertTrue(decoded.cameraSoundEnabled)
            assertEquals(SignatureFrameStyle.CLEAN_WHITE, decoded.signatureFrame.style)
            assertEquals(VideoQualityOption.UHD_4K_30, decoded.videoQuality)
            assertEquals(PhotoAspectRatio.RATIO_3_4, decoded.photoAspectRatio)
            assertFalse(decoded.proModeEnabled)
            assertEquals("non_existent_id", decoded.lastSelectedPresetId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt datastore file recovers cleanly to defaults`() = runTest {
        val file = File(tempFolder.newFolder(), "corrupt.preferences_pb")
        file.writeBytes(byteArrayOf(0x7F, 0x00, 0x13, 0x37, 0x42))

        val store = GekkaSettingsDataStore.createForFile(file, scope = backgroundScope)
        store.settingsFlow.test {
            val recovered = awaitItem()
            assertEquals(BuiltInPresets.DEFAULT.id, recovered.lastSelectedPresetId)
            assertTrue(recovered.videoStabilizationEnabled)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
