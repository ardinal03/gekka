package com.aex.gekka.ui.camera

import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.gekka.domain.usecase.DevelopCapturedJpegUseCase
import com.aex.gekka.domain.usecase.EvaluateSmartHintUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.StartVideoRecordingUseCase
import com.aex.gekka.domain.usecase.StopVideoRecordingUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.ui.FakeCameraGateway
import com.aex.gekka.ui.FakeMediaRepository
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.FakeVideoRecorderGateway
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CameraViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class Fixture(
        initialSettings: AppSettings = AppSettings(),
        var mandatorySound: Boolean = false,
        val cameraGateway: FakeCameraGateway = FakeCameraGateway()
    ) {
        val presetRepo = FakePresetRepository(initialSettings = initialSettings)
        val videoGateway = FakeVideoRecorderGateway()
        val mediaRepo = FakeMediaRepository()
        val thermalFlow = MutableStateFlow(ThermalLevel.NORMAL)
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val developQueue = BackgroundDevelopQueue(scope = appScope, workerDispatcher = Dispatchers.Unconfined)

        var nowMs: Long = 10_000L
        var shutterSoundCalls: Int = 0
        var videoStartSoundCalls: Int = 0
        var videoStopSoundCalls: Int = 0

        val viewModel = CameraViewModel(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            cameraGateway = cameraGateway,
            observePresets = ObservePresetsUseCase(presetRepo),
            observeAppSettings = ObserveAppSettingsUseCase(presetRepo),
            updateAppSettings = UpdateAppSettingsUseCase(presetRepo),
            toggleFavoritePreset = ToggleFavoritePresetUseCase(presetRepo),
            saveCustomPreset = SaveCustomPresetUseCase(presetRepo),
            resolveShaderGrade = ResolveShaderGradeUseCase(),
            evaluateSmartHint = EvaluateSmartHintUseCase(),
            applyPresetToCamera = ApplyPresetToCameraUseCase(cameraGateway),
            developCapturedJpeg = DevelopCapturedJpegUseCase(presetRepo, mediaRepo),
            backgroundDevelopQueue = developQueue,
            thermalLevelFlow = thermalFlow,
            onStartThermalMonitor = {},
            onStopThermalMonitor = {},
            onPlayShutterSound = { shutterSoundCalls++ },
            onPlayVideoStartSound = { videoStartSoundCalls++ },
            onPlayVideoStopSound = { videoStopSoundCalls++ },
            isShutterSoundMandatory = { mandatorySound },
            onReleaseShutterSound = {},
            startVideoRecording = StartVideoRecordingUseCase(mediaRepo, videoGateway),
            stopVideoRecording = StopVideoRecordingUseCase(mediaRepo, videoGateway),
            videoRecordingStateFlow = videoGateway.recordingState,
            hasEnoughStorage = mediaRepo::hasEnoughStorageBytes,
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            loadLut = { null },
            loadThumbnail = { null },
            teardownScope = appScope,
            clockMs = { nowMs }
        )

        fun close() {
            appScope.cancel()
        }
    }

    @Test
    fun `photo and video shutter sounds are silent by default and toggled independently`() = runBlocking {
        val fixture = Fixture(
            initialSettings = AppSettings(
                photoShutterSoundEnabled = false,
                videoShutterSoundEnabled = false
            )
        )
        try {
            // Default OFF: photo capture plays 0 shutter sounds
            fixture.viewModel.onPhotoShutterClicked()
            assertEquals(1, fixture.cameraGateway.captureCalls)
            assertEquals(0, fixture.shutterSoundCalls)

            // Enable PHOTO shutter sound only: photo plays click, video stays silent
            fixture.presetRepo.updateSettings { it.copy(photoShutterSoundEnabled = true) }
            assertTrue(fixture.viewModel.uiState.value.photoShutterSoundEnabled)
            assertFalse(fixture.viewModel.uiState.value.videoShutterSoundEnabled)
            fixture.viewModel.onPhotoShutterClicked()
            assertEquals(1, fixture.shutterSoundCalls)

            fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
            fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
            awaitCondition {
                fixture.viewModel.uiState.value.isRecordingVideo &&
                    !fixture.viewModel.uiState.value.isTransitioningVideo
            }
            assertEquals(0, fixture.videoStartSoundCalls)
            fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
            awaitCondition {
                !fixture.viewModel.uiState.value.isRecordingVideo &&
                    !fixture.viewModel.uiState.value.isTransitioningVideo
            }
            assertEquals(0, fixture.videoStopSoundCalls)

            // Enable VIDEO sound only (photo OFF): photo stays silent, video start & stop play
            fixture.presetRepo.updateSettings {
                it.copy(photoShutterSoundEnabled = false, videoShutterSoundEnabled = true)
            }
            fixture.viewModel.setCaptureMode(CaptureMode.PHOTO)
            fixture.viewModel.onPhotoShutterClicked()
            assertEquals(1, fixture.shutterSoundCalls)

            fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
            fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
            awaitCondition {
                fixture.viewModel.uiState.value.isRecordingVideo &&
                    !fixture.viewModel.uiState.value.isTransitioningVideo
            }
            assertEquals(1, fixture.videoStartSoundCalls)

            fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
            awaitCondition {
                !fixture.viewModel.uiState.value.isRecordingVideo &&
                    !fixture.viewModel.uiState.value.isTransitioningVideo
            }
            assertEquals(1, fixture.videoStopSoundCalls)

            // Disable both, but mark region as mandatory -> still plays
            fixture.presetRepo.updateSettings {
                it.copy(photoShutterSoundEnabled = false, videoShutterSoundEnabled = false)
            }
            fixture.mandatorySound = true
            fixture.viewModel.setCaptureMode(CaptureMode.PHOTO)
            fixture.viewModel.onPhotoShutterClicked()
            assertEquals(2, fixture.shutterSoundCalls)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `low storage blocks photo capture and video start with LowStorage feedback`() {
        val fixture = Fixture()
        try {
            fixture.mediaRepo.enoughStorage = false
            fixture.viewModel.onPhotoShutterClicked()
            assertEquals(0, fixture.cameraGateway.captureCalls)
            assertEquals(CameraFeedback.LowStorage, fixture.viewModel.uiState.value.feedback)

            fixture.viewModel.clearFeedback()
            fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
            fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
            assertEquals(0, fixture.videoGateway.startCalls)
            assertEquals(CameraFeedback.LowStorage, fixture.viewModel.uiState.value.feedback)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `surfaces CameraSessionState Error when active and auto-stops on VideoRecordingState Error`() = runBlocking {
        val fixture = Fixture()
        try {
            fixture.cameraGateway.mutableSessionState.value = CameraSessionState.Error("Device disconnected")
            assertEquals(CameraFeedback.CameraUnavailable, fixture.viewModel.uiState.value.feedback)

            fixture.viewModel.clearFeedback()
            fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
            fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
            awaitCondition { fixture.viewModel.uiState.value.isRecordingVideo }

            fixture.videoGateway.mutableRecordingState.value = VideoRecordingState.Error("Encoder fault")
            awaitCondition { !fixture.viewModel.uiState.value.isRecordingVideo }
            assertEquals(1, fixture.videoGateway.stopCalls)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `enforces 450ms camera flip cooldown and switches front and back lenses`() {
        val fixture = Fixture()
        try {
            assertTrue(fixture.viewModel.flipCamera())
            assertEquals(LensType.FRONT, fixture.viewModel.uiState.value.activeLens)

            // Immediate retry within 450ms must be rejected
            fixture.nowMs += 200L
            assertFalse(fixture.viewModel.flipCamera())
            assertEquals(LensType.FRONT, fixture.viewModel.uiState.value.activeLens)

            // After cooldown expires, flips back to WIDE
            fixture.nowMs += 300L
            assertTrue(fixture.viewModel.flipCamera())
            assertEquals(LensType.WIDE, fixture.viewModel.uiState.value.activeLens)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `passes exact screen full aspect override to develop pipeline in FULL mode`() = runBlocking {
        val fixture = Fixture(initialSettings = AppSettings(photoAspectRatio = PhotoAspectRatio.FULL))
        try {
            fixture.viewModel.updateFullAspectRatio(1080f / 2340f)
            fixture.viewModel.onPhotoShutterClicked()
            awaitCondition { fixture.mediaRepo.lastSavedFullAspectOverride != null }
            assertEquals(1080f / 2340f, fixture.mediaRepo.lastSavedFullAspectOverride ?: 0f, 0.0001f)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `volume shutter guard respects setting and open overlays`() {
        val fixture = Fixture(initialSettings = AppSettings(volumeShutterEnabled = true))
        try {
            assertTrue(fixture.viewModel.canHandleVolumeShutter())
            fixture.viewModel.openSettingsSheet()
            assertFalse(fixture.viewModel.canHandleVolumeShutter())
            fixture.viewModel.closeSettingsSheet()
            assertTrue(fixture.viewModel.canHandleVolumeShutter())

            fixture.presetRepo.updateSettings { it.copy(volumeShutterEnabled = false) }
            assertFalse(fixture.viewModel.canHandleVolumeShutter())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `saving custom preset persists active Grain and Glow optical FX`() = runBlocking {
        val fixture = Fixture()
        try {
            // Cycle grain from default -> next non-OFF level & enable glow
            while (fixture.viewModel.uiState.value.opticalFx.grain != GrainLevel.COARSE) {
                fixture.viewModel.cycleGrainLevel()
            }
            if (!fixture.viewModel.uiState.value.opticalFx.glowEnabled) {
                fixture.viewModel.toggleGlow()
            }
            fixture.viewModel.confirmSaveCustomPreset("Malam Retro")
            awaitCondition { fixture.presetRepo.presets.value.any { it.name == "Malam Retro" } }

            val saved = fixture.presetRepo.presets.value.first { it.name == "Malam Retro" }
            assertEquals(GrainLevel.COARSE, saved.defaultOpticalFx.grain)
            assertTrue(saved.defaultOpticalFx.glowEnabled)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `switching presets during active video updates live GPU look while locking Camera2 FPS and flash hints`() =
        runBlocking {
            val fixture = Fixture(
                initialSettings = AppSettings(videoQuality = VideoQualityOption.UHD_4K_60)
            )
            try {
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                awaitCondition {
                    fixture.viewModel.uiState.value.isRecordingVideo &&
                        !fixture.viewModel.uiState.value.isTransitioningVideo
                }

                val fpsBeforeSwitch = fixture.cameraGateway.lastTargetVideoFps
                val fpsChangesBefore = fixture.cameraGateway.targetVideoFpsChanges

                // Switching to 30fps-preferring Cinema 2383 mid-60fps clip must update GPU look without dropping Camera2 FPS
                fixture.viewModel.selectPreset(BuiltInPresets.CINEMA_2383)
                assertEquals(BuiltInPresets.CINEMA_2383.id, fixture.viewModel.uiState.value.activePreset.id)
                assertEquals(fpsBeforeSwitch, fixture.cameraGateway.lastTargetVideoFps)
                assertEquals(fpsChangesBefore, fixture.cameraGateway.targetVideoFpsChanges)

                // Switching to Party Flash mid-video must NOT prompt or enable Flash
                fixture.viewModel.selectPreset(BuiltInPresets.PARTY_FLASH)
                assertEquals(null, fixture.viewModel.uiState.value.activeHint)
                assertEquals(FlashMode.OFF, fixture.cameraGateway.lastFlashMode)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `forwards mirrorFrontCamera only on front lens and forwards keepOriginalPhoto`() = runBlocking {
        val fixture = Fixture(
            initialSettings = AppSettings(mirrorFrontCamera = true, keepOriginalPhoto = true)
        )
        try {
            fixture.viewModel.onPhotoShutterClicked()
            awaitCondition { fixture.mediaRepo.lastMirrorHorizontal != null }
            assertEquals(false, fixture.mediaRepo.lastMirrorHorizontal)
            assertEquals(true, fixture.mediaRepo.lastSaveOriginalCopy)

            fixture.mediaRepo.lastMirrorHorizontal = null
            fixture.viewModel.selectLens(LensType.FRONT)
            fixture.viewModel.onPhotoShutterClicked()
            awaitCondition { fixture.mediaRepo.lastMirrorHorizontal != null }
            assertEquals(true, fixture.mediaRepo.lastMirrorHorizontal)
            assertEquals(true, fixture.mediaRepo.lastSaveOriginalCopy)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `cycles S25U scene boosts and resets cleanly to standard when flash is turned on`() {
        val caps = DeviceCameraCapabilities(
            backCameraId = "0",
            frontCameraId = "1",
            availableBackLenses = listOf(LensType.WIDE, LensType.TELE_3X),
            hasFrontCamera = true,
            supportedExtensions = setOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH)
        )
        val fixture = Fixture(cameraGateway = FakeCameraGateway(initialCapabilities = caps))
        try {
            assertEquals(
                listOf(PhotoSceneBoost.STANDARD, PhotoSceneBoost.NIGHT, PhotoSceneBoost.PORTRAIT),
                fixture.viewModel.uiState.value.availableSceneBoosts
            )
            fixture.viewModel.cycleSceneBoost()
            assertEquals(PhotoSceneBoost.NIGHT, fixture.viewModel.uiState.value.activeSceneBoost)
            assertEquals(ExtensionMode.NIGHT, fixture.cameraGateway.lastExtensionMode)

            fixture.viewModel.cycleSceneBoost()
            assertEquals(PhotoSceneBoost.PORTRAIT, fixture.viewModel.uiState.value.activeSceneBoost)
            assertEquals(ExtensionMode.BOKEH, fixture.cameraGateway.lastExtensionMode)

            fixture.viewModel.setFlashMode(FlashMode.ON)
            assertEquals(PhotoSceneBoost.STANDARD, fixture.viewModel.uiState.value.activeSceneBoost)
            assertEquals(ExtensionMode.AUTO, fixture.cameraGateway.lastExtensionMode)
            assertEquals(CameraFeedback.SceneBoostReset, fixture.viewModel.uiState.value.feedback)
        } finally {
            fixture.close()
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
