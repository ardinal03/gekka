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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        repo: FakePresetRepository = FakePresetRepository(),
        resolver: FakeContentUriResolver = FakeContentUriResolver(),
        audioFeedback: FakeCameraAudioFeedback = FakeCameraAudioFeedback(),
        capabilitiesFlow: MutableStateFlow<DeviceCameraCapabilities> = MutableStateFlow(
            DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)
        )
    ): SettingsViewModel = SettingsViewModel(
        deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
        observeAppSettings = ObserveAppSettingsUseCase(repo),
        updateAppSettings = UpdateAppSettingsUseCase(repo),
        observePresets = ObservePresetsUseCase(repo),
        renameCustomPreset = RenameCustomPresetUseCase(repo),
        deleteCustomPreset = DeleteCustomPresetUseCase(repo),
        importCubeLut = ImportCubeLutUseCase(repo),
        contentUriResolver = resolver,
        audioFeedback = audioFeedback,
        capabilitiesFlow = capabilitiesFlow,
        ioDispatcher = mainDispatcherRule.dispatcher,
        defaultDispatcher = mainDispatcherRule.dispatcher
    )

    @Test
    fun `updates unified camera sound, video stabilization and settings toggles cleanly`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel()
            runCurrent()

            assertFalse(vm.uiState.value.settings.cameraSoundEnabled)
            assertTrue(vm.uiState.value.settings.videoStabilizationEnabled)
            assertTrue(vm.uiState.value.settings.mirrorFrontCamera)
            assertFalse(vm.uiState.value.settings.keepOriginalPhoto)

            vm.setCameraSoundEnabled(true)
            vm.setVideoStabilizationEnabled(false)
            vm.setMirrorFrontCamera(false)
            vm.setKeepOriginalPhoto(true)
            vm.setProModeEnabled(true)
            advanceUntilIdle()

            val s = vm.uiState.value.settings
            assertTrue(s.cameraSoundEnabled)
            assertFalse(s.videoStabilizationEnabled)
            assertFalse(s.mirrorFrontCamera)
            assertTrue(s.keepOriginalPhoto)
            assertTrue(s.proModeEnabled)
        }

    @Test
    fun `mandatory shutter sound locks cameraSoundEnabled and raw toggle respects capability`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakePresetRepository()
            val caps = MutableStateFlow(
                DeviceCameraCapabilities(backCameraId = "0", frontCameraId = "1", supportsRawSensor = false)
            )
            val vm = createViewModel(
                repo = repo,
                audioFeedback = FakeCameraAudioFeedback(mandatory = true),
                capabilitiesFlow = caps
            )
            runCurrent()

            assertTrue(vm.uiState.value.isShutterSoundMandatory)
            vm.setCameraSoundEnabled(false)
            vm.setSaveOrganicDng(true)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.settings.cameraSoundEnabled)
            assertFalse(vm.uiState.value.settings.saveOrganicDng)

            caps.value = caps.value.copy(supportsRawSensor = true)
            runCurrent()
            assertTrue(vm.uiState.value.supportsRawSensor)
            vm.setSaveOrganicDng(true)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.settings.saveOrganicDng)
        }

    @Test
    fun `surfaces PresetActionFailed when rename or delete fails and succeeds when repo allows`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repo = FakePresetRepository()
            val custom = repo.saveCustomPreset("My Look", "Warm", ColorGradeParams())
            repo.renameResult = false
            repo.deleteResult = false

            val vm = createViewModel(repo = repo)
            runCurrent()

            vm.startRenamePreset(custom)
            vm.confirmRenamePreset("   ")
            advanceUntilIdle()
            assertNull(vm.uiState.value.renamingPreset)
            assertNull(vm.uiState.value.feedback)

            vm.startRenamePreset(custom)
            vm.confirmRenamePreset("My Look")
            advanceUntilIdle()
            assertNull(vm.uiState.value.feedback)

            vm.startRenamePreset(custom)
            vm.confirmRenamePreset("Renamed")
            advanceUntilIdle()
            assertEquals(SettingsFeedback.PresetActionFailed, vm.uiState.value.feedback)

            vm.clearFeedback()
            vm.deletePreset(custom.id)
            advanceUntilIdle()
            assertEquals(SettingsFeedback.PresetActionFailed, vm.uiState.value.feedback)

            repo.renameResult = true
            repo.deleteResult = true
            vm.startRenamePreset(custom)
            vm.confirmRenamePreset("A".repeat(60))
            advanceUntilIdle()
            assertEquals(SettingsFeedback.PresetRenamed("A".repeat(40)), vm.uiState.value.feedback)

            vm.requestDeletePreset(custom)
            assertEquals(custom.id, vm.uiState.value.pendingDeletePreset?.id)
            vm.confirmDeletePreset()
            advanceUntilIdle()
            assertEquals(SettingsFeedback.PresetDeleted, vm.uiState.value.feedback)
            assertNull(vm.uiState.value.pendingDeletePreset)

            vm.onSheetDismissed()
            assertNull(vm.uiState.value.feedback)
        }

    @Test
    fun `importCubeLutFromUri handles success, null stream, exception and picker unavailable`() =
        runTest(mainDispatcherRule.dispatcher) {
            val resolver = FakeContentUriResolver(
                openStream = { uri ->
                    when (uri) {
                        "content://valid" -> ByteArrayInputStream("LUT_3D_SIZE 2\n".toByteArray())
                        "content://throws" -> error("read error")
                        else -> null
                    }
                },
                displayName = { "Golden Film" }
            )
            val vm = createViewModel(resolver = resolver)
            runCurrent()

            vm.importCubeLutFromUri("content://valid")
            advanceUntilIdle()
            assertEquals(SettingsFeedback.LutImported("Golden Film"), vm.uiState.value.feedback)

            vm.importCubeLutFromUri("content://missing")
            advanceUntilIdle()
            assertEquals(SettingsFeedback.LutImportFailed, vm.uiState.value.feedback)

            vm.importCubeLutFromUri("content://throws")
            advanceUntilIdle()
            assertEquals(SettingsFeedback.LutImportFailed, vm.uiState.value.feedback)

            vm.clearFeedback()
            vm.onLutPickerUnavailable()
            assertEquals(SettingsFeedback.LutImportFailed, vm.uiState.value.feedback)
        }

    @Test
    fun `turbine observes reactive settings emissions on toggle`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel()

            vm.uiState.test {
                val initial = awaitItem()
                assertFalse(initial.settings.proModeEnabled)

                vm.setProModeEnabled(true)
                runCurrent()
                val updated = expectMostRecentItem()
                assertTrue(updated.settings.proModeEnabled)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
