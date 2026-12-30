package com.aex.gekka.ui.settings

import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.usecase.DeleteCustomPresetUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.RenameCustomPresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `updates shutter sound and all settings toggles cleanly`() {
        val repo = FakePresetRepository()
        val vm = SettingsViewModel(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            observeAppSettings = ObserveAppSettingsUseCase(repo),
            updateAppSettings = UpdateAppSettingsUseCase(repo),
            observePresets = ObservePresetsUseCase(repo),
            renameCustomPreset = RenameCustomPresetUseCase(repo),
            deleteCustomPreset = DeleteCustomPresetUseCase(repo),
            importCubeLut = ImportCubeLutUseCase(repo),
            openContentStream = { null }
        )

        assertFalse(vm.uiState.value.settings.photoShutterSoundEnabled)
        assertFalse(vm.uiState.value.settings.videoShutterSoundEnabled)
        vm.setPhotoShutterSoundEnabled(true)
        assertTrue(vm.uiState.value.settings.photoShutterSoundEnabled)
        assertFalse(vm.uiState.value.settings.videoShutterSoundEnabled)
        vm.setVideoShutterSoundEnabled(true)
        assertTrue(vm.uiState.value.settings.videoShutterSoundEnabled)
        vm.setPhotoShutterSoundEnabled(false)
        assertFalse(vm.uiState.value.settings.photoShutterSoundEnabled)
        assertTrue(vm.uiState.value.settings.videoShutterSoundEnabled)
        vm.setVideoShutterSoundEnabled(false)
        assertFalse(vm.uiState.value.settings.videoShutterSoundEnabled)

        vm.setVideoQuality(VideoQualityOption.UHD_4K_60)
        vm.setSignatureFrameEnabled(true)
        vm.setSignatureFrameStyle(SignatureFrameStyle.MATTE_BLACK)
        vm.setVolumeShutterEnabled(false)
        vm.setDateStampEnabled(true)
        vm.setMirrorFrontCamera(false)
        vm.setKeepOriginalPhoto(true)
        vm.setProModeEnabled(true)

        val s = vm.uiState.value.settings
        assertEquals(VideoQualityOption.UHD_4K_60, s.videoQuality)
        assertTrue(s.signatureFrame.enabled)
        assertEquals(SignatureFrameStyle.MATTE_BLACK, s.signatureFrame.style)
        assertFalse(s.volumeShutterEnabled)
        assertTrue(s.dateStampEnabled)
        assertFalse(s.mirrorFrontCamera)
        assertTrue(s.keepOriginalPhoto)
        assertTrue(s.proModeEnabled)
    }

    @Test
    fun `surfaces PresetActionFailed when rename or delete fails`() = runBlocking {
        val repo = FakePresetRepository()
        val custom = repo.saveCustomPreset("My Look", "Warm", ColorGradeParams())
        repo.renameResult = false
        repo.deleteResult = false

        val vm = SettingsViewModel(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            observeAppSettings = ObserveAppSettingsUseCase(repo),
            updateAppSettings = UpdateAppSettingsUseCase(repo),
            observePresets = ObservePresetsUseCase(repo),
            renameCustomPreset = RenameCustomPresetUseCase(repo),
            deleteCustomPreset = DeleteCustomPresetUseCase(repo),
            importCubeLut = ImportCubeLutUseCase(repo),
            openContentStream = { null }
        )

        vm.startRenamePreset(custom)
        vm.confirmRenamePreset("Renamed")
        awaitCondition { vm.uiState.value.feedback == SettingsFeedback.PresetActionFailed }

        vm.clearFeedback()
        vm.deletePreset(custom.id)
        awaitCondition { vm.uiState.value.feedback == SettingsFeedback.PresetActionFailed }
    }

    private suspend fun awaitCondition(timeoutMs: Long = 1_500L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(10L)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", predicate())
    }
}
