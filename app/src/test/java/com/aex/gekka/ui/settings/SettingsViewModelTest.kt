package com.aex.gekka.ui.settings

import app.cash.turbine.test
import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.usecase.DeleteCustomPresetUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.RenameCustomPresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.ui.FakeCameraAudioFeedback
import com.aex.gekka.ui.FakeContentUriResolver
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    fun `updates unified camera sound, video stabilization and settings toggles cleanly`() {
        val repo = FakePresetRepository()
        val vm = SettingsViewModel(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            observeAppSettings = ObserveAppSettingsUseCase(repo),
            updateAppSettings = UpdateAppSettingsUseCase(repo),
            observePresets = ObservePresetsUseCase(repo),
            renameCustomPreset = RenameCustomPresetUseCase(repo),
            deleteCustomPreset = DeleteCustomPresetUseCase(repo),
            importCubeLut = ImportCubeLutUseCase(repo),
            contentUriResolver = FakeContentUriResolver(),
            audioFeedback = FakeCameraAudioFeedback(),
            capabilitiesFlow = MutableStateFlow(DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)),
            ioDispatcher = Dispatchers.Unconfined
        )

        assertFalse(vm.uiState.value.settings.cameraSoundEnabled)
        assertTrue(vm.uiState.value.settings.videoStabilizationEnabled)
        assertTrue(vm.uiState.value.settings.mirrorFrontCamera)
        assertFalse(vm.uiState.value.settings.keepOriginalPhoto)

        vm.setCameraSoundEnabled(true)
        vm.setVideoStabilizationEnabled(false)
        vm.setMirrorFrontCamera(false)
        vm.setKeepOriginalPhoto(true)
        vm.setProModeEnabled(true)

        val s = vm.uiState.value.settings
        assertTrue(s.cameraSoundEnabled)
        assertFalse(s.videoStabilizationEnabled)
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
            contentUriResolver = FakeContentUriResolver(),
            audioFeedback = FakeCameraAudioFeedback(),
            capabilitiesFlow = MutableStateFlow(DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)),
            ioDispatcher = Dispatchers.Unconfined
        )

        vm.startRenamePreset(custom)
        vm.confirmRenamePreset("Renamed")
        awaitCondition { vm.uiState.value.feedback == SettingsFeedback.PresetActionFailed }

        vm.clearFeedback()
        vm.deletePreset(custom.id)
        awaitCondition { vm.uiState.value.feedback == SettingsFeedback.PresetActionFailed }

        vm.setSaveOrganicDng(true)
        awaitCondition { vm.uiState.value.settings.saveOrganicDng }
    }

    @Test
    fun `turbine observes reactive settings emissions on toggle`() = runBlocking {
        val repo = FakePresetRepository()
        val vm = SettingsViewModel(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            observeAppSettings = ObserveAppSettingsUseCase(repo),
            updateAppSettings = UpdateAppSettingsUseCase(repo),
            observePresets = ObservePresetsUseCase(repo),
            renameCustomPreset = RenameCustomPresetUseCase(repo),
            deleteCustomPreset = DeleteCustomPresetUseCase(repo),
            importCubeLut = ImportCubeLutUseCase(repo),
            contentUriResolver = FakeContentUriResolver(),
            audioFeedback = FakeCameraAudioFeedback(),
            capabilitiesFlow = MutableStateFlow(DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)),
            ioDispatcher = Dispatchers.Unconfined
        )

        vm.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.settings.proModeEnabled)

            vm.setProModeEnabled(true)
            val updated = expectMostRecentItem()
            assertTrue(updated.settings.proModeEnabled)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun awaitCondition(timeoutMs: Long = 1_500L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(10L)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", predicate())
    }
}
