package com.aex.gekka.ui.camera

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.hints.SmartHintEvaluator
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.TimerOption
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.gekka.domain.usecase.DevelopCapturedJpegUseCase
import com.aex.gekka.domain.usecase.EvaluateSmartHintUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.PauseVideoRecordingUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.ResumeVideoRecordingUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.SaveVideoSnapshotUseCase
import com.aex.gekka.domain.usecase.StartVideoRecordingUseCase
import com.aex.gekka.domain.usecase.StopVideoRecordingUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.ui.FakeCameraAudioFeedback
import com.aex.gekka.ui.FakeCameraGateway
import com.aex.gekka.ui.FakeElapsedClock
import com.aex.gekka.ui.FakeGalleryPreviewFacade
import com.aex.gekka.ui.FakeMediaRepository
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.FakeThermalStateSource
import com.aex.gekka.ui.FakeVideoRecorderGateway
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private inner class Fixture(
        initialSettings: AppSettings = AppSettings(),
        initialMandatorySound: Boolean = false,
        val cameraGateway: FakeCameraGateway = FakeCameraGateway(),
        supportedVideoQualities: List<VideoQualityOption> = VideoQualityOption.entries,
        loadLut: (String) -> CubeLutData? = { null },
        saveOrganicDngBytes: suspend (ByteArray, String) -> MediaUri? = { _, _ -> null },
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        dispatcher: CoroutineDispatcher = mainDispatcherRule.dispatcher,
        ioDispatcher: CoroutineDispatcher = dispatcher
    ) {
        val presetRepo = FakePresetRepository(initialSettings = initialSettings)
        val videoGateway = FakeVideoRecorderGateway()
        val mediaRepo = FakeMediaRepository().apply {
            onSaveOrganicDng = saveOrganicDngBytes
        }
        val thermalSource = FakeThermalStateSource()
        val thermalFlow = thermalSource.mutableThermalLevel
        val audioFeedback = FakeCameraAudioFeedback(mandatory = initialMandatorySound)
        val elapsedClock = FakeElapsedClock(10_000L)
        val previewFacade = FakeGalleryPreviewFacade(lutLoader = loadLut)
        val appScope = CoroutineScope(SupervisorJob() + dispatcher)
        val developQueue = BackgroundDevelopQueue(scope = appScope, workerDispatcher = dispatcher)

        var nowMs: Long
            get() = elapsedClock.nowMs
            set(value) { elapsedClock.nowMs = value }
        var mandatorySound: Boolean
            get() = audioFeedback.mandatory
            set(value) { audioFeedback.mandatory = value }
        val shutterSoundCalls: Int get() = audioFeedback.shutterSoundCalls
        val videoStartSoundCalls: Int get() = audioFeedback.videoStartSoundCalls
        val videoStopSoundCalls: Int get() = audioFeedback.videoStopSoundCalls

        val viewModel = CameraViewModel(
            savedStateHandle = savedStateHandle,
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            cameraGateway = cameraGateway,
            mediaRepository = mediaRepo,
            observePresets = ObservePresetsUseCase(presetRepo),
            observeAppSettings = ObserveAppSettingsUseCase(presetRepo),
            updateAppSettings = UpdateAppSettingsUseCase(presetRepo),
            toggleFavoritePreset = ToggleFavoritePresetUseCase(presetRepo),
            saveCustomPreset = SaveCustomPresetUseCase(presetRepo),
            resolveShaderGrade = ResolveShaderGradeUseCase(),
            evaluateSmartHint = EvaluateSmartHintUseCase(SmartHintEvaluator()),
            applyPresetToCamera = ApplyPresetToCameraUseCase(cameraGateway),
            developCapturedJpeg = DevelopCapturedJpegUseCase(presetRepo, mediaRepo, dispatcher),
            backgroundDevelopQueue = developQueue,
            thermalStateSource = thermalSource,
            audioFeedback = audioFeedback,
            startVideoRecording = StartVideoRecordingUseCase(mediaRepo, videoGateway),
            stopVideoRecording = StopVideoRecordingUseCase(mediaRepo, videoGateway),
            pauseVideoRecording = PauseVideoRecordingUseCase(videoGateway),
            resumeVideoRecording = ResumeVideoRecordingUseCase(videoGateway),
            saveVideoSnapshot = SaveVideoSnapshotUseCase(mediaRepo),
            supportedVideoQualities = supportedVideoQualities,
            videoRecordingStateFlow = videoGateway.recordingState,
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            galleryPreviewFacade = previewFacade,
            teardownScope = appScope,
            ioDispatcher = ioDispatcher,
            elapsedClock = elapsedClock
        )

        fun close() {
            viewModel.viewModelScope.cancel()
            appScope.cancel()
        }
    }

    @Test
    fun `unified camera sound is silent by default and controls photo and video audio together`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture(
                initialSettings = AppSettings(cameraSoundEnabled = false)
            )
            try {
                runCurrent()
                // Default OFF: photo capture & video recording stay silent
                fixture.viewModel.onPhotoShutterClicked()
                runCurrent()
                assertEquals(1, fixture.cameraGateway.captureCalls)
                assertEquals(0, fixture.shutterSoundCalls)

                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertEquals(0, fixture.videoStartSoundCalls)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                advanceUntilIdle()
                assertFalse(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertEquals(0, fixture.videoStopSoundCalls)

                // Enable unified camera sound: photo click & video start/stop chimes all play
                fixture.presetRepo.updateSettings { it.copy(cameraSoundEnabled = true) }
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.cameraSoundEnabled)
                fixture.viewModel.setCaptureMode(CaptureMode.PHOTO)
                fixture.viewModel.onPhotoShutterClicked()
                runCurrent()
                assertEquals(1, fixture.shutterSoundCalls)

                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertEquals(1, fixture.videoStartSoundCalls)

                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                advanceUntilIdle()
                assertFalse(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertEquals(1, fixture.videoStopSoundCalls)

                // Disable again, but mark region as mandatory -> still plays
                fixture.presetRepo.updateSettings { it.copy(cameraSoundEnabled = false) }
                runCurrent()
                fixture.mandatorySound = true
                fixture.viewModel.setCaptureMode(CaptureMode.PHOTO)
                fixture.viewModel.onPhotoShutterClicked()
                runCurrent()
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
    fun `surfaces CameraSessionState Error when active and auto-stops on VideoRecordingState Error`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                runCurrent()
                fixture.cameraGateway.mutableSessionState.value = CameraSessionState.Error("Device disconnected")
                runCurrent()
                assertEquals(CameraFeedback.CameraUnavailable, fixture.viewModel.uiState.value.feedback)

                fixture.viewModel.clearFeedback()
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)

                fixture.videoGateway.mutableRecordingState.value = VideoRecordingState.Error("Encoder fault")
                advanceUntilIdle()
                assertFalse(fixture.viewModel.uiState.value.isRecordingVideo)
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
    fun `passes exact screen full aspect override to develop pipeline in FULL mode`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture(initialSettings = AppSettings(photoAspectRatio = PhotoAspectRatio.FULL))
            try {
                runCurrent()
                fixture.viewModel.updateFullAspectRatio(1080f / 2340f)
                fixture.viewModel.onPhotoShutterClicked()
                advanceUntilIdle()
                assertEquals(1080f / 2340f, fixture.mediaRepo.lastSavedFullAspectOverride ?: 0f, 0.0001f)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `volume shutter guard blocks only when modal sheets are open and video torch toggles cleanly`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                runCurrent()
                assertTrue(fixture.viewModel.canHandleVolumeShutter())
                fixture.viewModel.openSettingsSheet()
                assertFalse(fixture.viewModel.canHandleVolumeShutter())
                fixture.viewModel.closeSettingsSheet()
                assertTrue(fixture.viewModel.canHandleVolumeShutter())

                // Video torch toggles ON/OFF on rear video and auto-resets on front camera or photo mode
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoTorch()
                assertEquals(FlashMode.ON, fixture.viewModel.uiState.value.flashMode)
                fixture.viewModel.selectLens(LensType.FRONT)
                assertEquals(FlashMode.OFF, fixture.viewModel.uiState.value.flashMode)
                fixture.viewModel.toggleVideoTorch()
                assertEquals(FlashMode.OFF, fixture.viewModel.uiState.value.flashMode)

                // Date stamp toggles cleanly from QuickControlTray
                assertFalse(fixture.viewModel.uiState.value.opticalFx.dateStampEnabled)
                fixture.viewModel.toggleDateStampQuick()
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.opticalFx.dateStampEnabled)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `saving custom preset persists active Grain and Glow optical FX`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                runCurrent()
                // Cycle grain from default -> next non-OFF level & enable glow
                while (fixture.viewModel.uiState.value.opticalFx.grain != GrainLevel.COARSE) {
                    fixture.viewModel.cycleGrainLevel()
                }
                if (!fixture.viewModel.uiState.value.opticalFx.glowEnabled) {
                    fixture.viewModel.toggleGlow()
                }
                fixture.viewModel.confirmSaveCustomPreset("Malam Retro")
                advanceUntilIdle()

                val saved = fixture.presetRepo.presets.value.first { it.name == "Malam Retro" }
                assertEquals(GrainLevel.COARSE, saved.defaultOpticalFx.grain)
                assertTrue(saved.defaultOpticalFx.glowEnabled)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `switching presets during active video updates live GPU look while locking Camera2 FPS and flash hints`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture(
                initialSettings = AppSettings(videoQuality = VideoQualityOption.UHD_4K_60)
            )
            try {
                runCurrent()
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)

                val fpsBeforeSwitch = fixture.cameraGateway.lastTargetVideoFps
                val fpsChangesBefore = fixture.cameraGateway.targetVideoFpsChanges

                // Switching to 30fps-preferring Cinema 2383 mid-60fps clip must update GPU look without dropping Camera2 FPS
                fixture.viewModel.selectPreset(BuiltInPresets.CINEMA_2383)
                runCurrent()
                assertEquals(BuiltInPresets.CINEMA_2383.id, fixture.viewModel.uiState.value.activePreset.id)
                assertEquals(fpsBeforeSwitch, fixture.cameraGateway.lastTargetVideoFps)
                assertEquals(fpsChangesBefore, fixture.cameraGateway.targetVideoFpsChanges)

                // Switching to Party Flash mid-video must NOT prompt or enable Flash
                fixture.viewModel.selectPreset(BuiltInPresets.PARTY_FLASH)
                runCurrent()
                assertEquals(null, fixture.viewModel.uiState.value.activeHint)
                assertEquals(FlashMode.OFF, fixture.cameraGateway.lastFlashMode)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `forwards mirrorFrontCamera only on front lens and forwards keepOriginalPhoto`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture(
                initialSettings = AppSettings(mirrorFrontCamera = true, keepOriginalPhoto = true)
            )
            try {
                runCurrent()
                fixture.viewModel.onPhotoShutterClicked()
                advanceUntilIdle()
                assertEquals(false, fixture.mediaRepo.lastMirrorHorizontal)
                assertEquals(true, fixture.mediaRepo.lastSaveOriginalCopy)

                fixture.mediaRepo.lastMirrorHorizontal = null
                fixture.viewModel.selectLens(LensType.FRONT)
                fixture.viewModel.onPhotoShutterClicked()
                advanceUntilIdle()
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
            availableBackLenses = persistentListOf(LensType.WIDE, LensType.TELE_3X),
            hasFrontCamera = true,
            supportedExtensions = persistentSetOf(ExtensionMode.AUTO, ExtensionMode.NIGHT, ExtensionMode.BOKEH)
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

    @Test
    fun `pauses resumes and stops video cleanly while muting mic honors setting`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                runCurrent()
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                assertTrue(fixture.viewModel.uiState.value.recordVideoAudio)
                fixture.viewModel.toggleVideoAudio()
                runCurrent()
                assertFalse(fixture.viewModel.uiState.value.recordVideoAudio)
                assertFalse(fixture.presetRepo.settings.value.recordVideoAudio)

                // Even when OS audio permission is true, user's mic mute toggle starts silent video
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertEquals(false, fixture.videoGateway.lastWithAudio)

                // Pause then resume
                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isVideoPaused)
                assertEquals(1, fixture.videoGateway.pauseCalls)

                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertFalse(fixture.viewModel.uiState.value.isVideoPaused)
                assertEquals(1, fixture.videoGateway.resumeCalls)

                // Pause again and stop directly from paused state
                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isVideoPaused)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                advanceUntilIdle()
                assertFalse(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                assertFalse(fixture.viewModel.uiState.value.isVideoPaused)
                assertEquals(CameraFeedback.VideoSaved, fixture.viewModel.uiState.value.feedback)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `clamps unsupported video quality and resets stuck snapshot flag on host pause`() =
        runTest(mainDispatcherRule.dispatcher) {
            val a73Qualities = listOf(
                VideoQualityOption.FHD_1080_30,
                VideoQualityOption.FHD_1080_60,
                VideoQualityOption.UHD_4K_30
            )
            val fixture = Fixture(
                initialSettings = AppSettings(videoQuality = VideoQualityOption.UHD_4K_60),
                supportedVideoQualities = a73Qualities
            )
            try {
                runCurrent()
                assertEquals(VideoQualityOption.UHD_4K_30, fixture.viewModel.uiState.value.videoQuality)
                assertEquals(a73Qualities, fixture.viewModel.uiState.value.supportedVideoQualities)

                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)

                assertTrue(fixture.viewModel.markTakingVideoSnapshot())
                assertTrue(fixture.viewModel.uiState.value.isTakingVideoSnapshot)
                // Duplicate tap while in flight is ignored
                assertFalse(fixture.viewModel.markTakingVideoSnapshot())

                // Host pause clears stuck snapshot flag cleanly
                fixture.viewModel.onHostPaused()
                assertFalse(fixture.viewModel.uiState.value.isTakingVideoSnapshot)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `holds previous resolvedGrade across DataStore emission until async LUT commits atomically`() =
        runTest(mainDispatcherRule.dispatcher) {
            val identityLut = CubeLutData(
                title = "Identity",
                size = 2,
                domainMin = floatArrayOf(0f, 0f, 0f),
                domainMax = floatArrayOf(1f, 1f, 1f),
                rgbData = FloatArray(2 * 2 * 2 * 3)
            )
            val targetPreset = BuiltInPresets.CINEMA_2383
            val ioTestDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(
                kotlinx.coroutines.test.TestCoroutineScheduler()
            )
            val fixture = Fixture(
                loadLut = { identityLut },
                ioDispatcher = ioTestDispatcher
            )
            try {
                runCurrent()
                ioTestDispatcher.scheduler.advanceUntilIdle()
                runCurrent()
                val gradeBefore = fixture.viewModel.uiState.value.resolvedGrade

                fixture.viewModel.selectPreset(targetPreset)
                runCurrent()

                // Even though DataStore already emitted lastSelectedPresetId = targetPreset, resolvedGrade stays
                // locked to the previous look until loadLut completes so GPU never blinks `newGrade + oldLut`.
                assertEquals(targetPreset.id, fixture.presetRepo.settings.value.lastSelectedPresetId)
                assertEquals(gradeBefore, fixture.viewModel.uiState.value.resolvedGrade)

                ioTestDispatcher.scheduler.advanceUntilIdle()
                advanceUntilIdle()
                val expectedGrade = ResolveShaderGradeUseCase()(
                    targetPreset,
                    com.aex.gekka.domain.model.SimpleTweak.DEFAULT,
                    targetPreset.defaultOpticalFx
                )
                assertEquals(expectedGrade, fixture.viewModel.uiState.value.resolvedGrade)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `AE AF lock honors hardware capability suspends on EV drag and unlocks on tap or lens switch`() {
        val fixture = Fixture()
        try {
            fixture.cameraGateway.canLockAeAfResult = false
            assertFalse(fixture.viewModel.onLongPressLockAeAf(0.5f, 0.5f))
            assertFalse(fixture.viewModel.uiState.value.isAeAfLocked)

            fixture.cameraGateway.canLockAeAfResult = true
            assertTrue(fixture.viewModel.onLongPressLockAeAf(0.5f, 0.5f))
            assertTrue(fixture.viewModel.uiState.value.isAeAfLocked)
            assertTrue(fixture.cameraGateway.isAeAfLocked)

            fixture.viewModel.setAeLockSuspendedForEvDrag(true)
            assertTrue(fixture.cameraGateway.isAeLockSuspendedForEv)
            fixture.viewModel.setAeLockSuspendedForEvDrag(false)
            assertFalse(fixture.cameraGateway.isAeLockSuspendedForEv)

            // Tapping elsewhere unlocks AE/AF back to auto
            fixture.viewModel.onTapToFocus(0.2f, 0.2f)
            assertFalse(fixture.viewModel.uiState.value.isAeAfLocked)
            assertFalse(fixture.cameraGateway.isAeAfLocked)

            // Re-lock then lens switch unlocks
            assertTrue(fixture.viewModel.onLongPressLockAeAf(0.4f, 0.4f))
            fixture.viewModel.selectLens(LensType.FRONT)
            assertFalse(fixture.viewModel.uiState.value.isAeAfLocked)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `video countdown cancels cleanly and paused flip gates resume until new camera settles`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                runCurrent()
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.setTimerOption(com.aex.gekka.domain.model.TimerOption.THREE_SEC)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.countdownSeconds > 0)
                // Re-tap cancels countdown without starting or stopping recorder
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertEquals(0, fixture.viewModel.uiState.value.countdownSeconds)
                assertEquals(0, fixture.videoGateway.startCalls)
                assertEquals(0, fixture.videoGateway.stopCalls)

                // Start immediately with timer OFF, pause, then flip Back -> Front while paused
                fixture.viewModel.setTimerOption(com.aex.gekka.domain.model.TimerOption.OFF)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)
                assertFalse(fixture.viewModel.uiState.value.isTransitioningVideo)
                // Flip blocked during active REC
                assertFalse(fixture.viewModel.canFlipCamera())

                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isVideoPaused)
                // Flip allowed while PAUSED!
                assertTrue(fixture.viewModel.canFlipCamera())
                assertTrue(fixture.viewModel.flipCamera())
                assertEquals(LensType.FRONT, fixture.viewModel.uiState.value.activeLens)
                assertTrue(fixture.viewModel.uiState.value.isFlippingCameraWhilePaused)

                // Resume is blocked until new camera's first frame settles
                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertEquals(0, fixture.videoGateway.resumeCalls)

                fixture.viewModel.onCameraFlipSettled()
                assertFalse(fixture.viewModel.uiState.value.isFlippingCameraWhilePaused)
                fixture.viewModel.togglePauseVideoRecording()
                runCurrent()
                assertFalse(fixture.viewModel.uiState.value.isVideoPaused)
                assertEquals(1, fixture.videoGateway.resumeCalls)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `organic raw boost captures RAW burst when supported and falls back to JPEG when null`() =
        runTest(mainDispatcherRule.dispatcher) {
            val rawCaps = DeviceCameraCapabilities(
                backCameraId = "0",
                frontCameraId = "1",
                availableBackLenses = persistentListOf(
                    LensType.ULTRAWIDE,
                    LensType.WIDE,
                    LensType.PERISCOPE_5X
                ),
                hasFrontCamera = true,
                minZoomRatio = 0.6f,
                maxZoomRatio = 10.0f,
                supportsRawSensor = true
            )
            var dngSavedCount = 0
            val fixture = Fixture(
                cameraGateway = FakeCameraGateway(initialCapabilities = rawCaps),
                saveOrganicDngBytes = { _, _ ->
                    dngSavedCount++
                    MediaUri("content://media/external/images/media/999")
                }
            )
            try {
                fixture.viewModel.setTimerOption(com.aex.gekka.domain.model.TimerOption.OFF)
                runCurrent()
                assertTrue(
                    com.aex.gekka.domain.model.PhotoSceneBoost.ORGANIC in
                        fixture.viewModel.uiState.value.availableSceneBoosts
                )
                fixture.viewModel.setSceneBoost(com.aex.gekka.domain.model.PhotoSceneBoost.ORGANIC)
                assertTrue(fixture.cameraGateway.organicRawModeActive)

                // 1. Dark scene (ISO 1600 -> 5 frames), organic returns JPEG + DNG
                fixture.cameraGateway.mutableSceneMetrics.value = com.aex.gekka.domain.model.SceneMetrics(iso = 1600)
                fixture.presetRepo.updateSettings { it.copy(saveOrganicDng = true) }
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.saveOrganicDng)

                fixture.cameraGateway.organicResultToReturn = com.aex.gekka.domain.model.OrganicCaptureResult(
                    jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0xFF.toByte(), 0xD9.toByte()),
                    dngBytes = byteArrayOf(0x49, 0x49, 0x2A, 0x00)
                )
                fixture.viewModel.onPhotoShutterClicked()
                advanceUntilIdle()
                assertEquals(1, fixture.cameraGateway.organicCaptureCalls)
                assertEquals(1, dngSavedCount)
                assertEquals(5, fixture.cameraGateway.lastOrganicFrameCount)
                assertTrue(fixture.cameraGateway.lastOrganicIncludeDng)
                assertEquals(0, fixture.cameraGateway.captureCalls)

                // 2. If organic returns null, silently falls back to standard JPEG
                fixture.cameraGateway.organicResultToReturn = null
                assertFalse(fixture.viewModel.uiState.value.isCapturing)
                fixture.viewModel.onPhotoShutterClicked()
                advanceUntilIdle()
                assertEquals(1, fixture.cameraGateway.captureCalls)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `turbine observes reactive capture mode and grid emissions`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                fixture.viewModel.uiState.test {
                    val initial = awaitItem()
                    assertEquals(CaptureMode.PHOTO, initial.captureMode)

                    fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                    runCurrent()
                    val videoState = expectMostRecentItem()
                    assertEquals(CaptureMode.VIDEO, videoState.captureMode)
                    cancelAndIgnoreRemainingEvents()
                }
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `savedStateHandle restores capture mode lens tab flash and timer across process death`() =
        runTest(mainDispatcherRule.dispatcher) {
            val analogPreset = BuiltInPresets.ALL.first { it.category == PresetCategory.ANALOG }
            val handle = SavedStateHandle(
                mapOf(
                    CameraViewModel.KEY_CAPTURE_MODE to CaptureMode.VIDEO.name,
                    CameraViewModel.KEY_ACTIVE_LENS to LensType.WIDE.name,
                    CameraViewModel.KEY_ACTIVE_PRESET_TAB to PresetTab.ANALOG.name,
                    CameraViewModel.KEY_FLASH_MODE to FlashMode.ON.name,
                    CameraViewModel.KEY_TIMER_OPTION to TimerOption.TEN_SEC.name
                )
            )
            val fixture = Fixture(
                initialSettings = AppSettings(lastSelectedPresetId = analogPreset.id),
                savedStateHandle = handle
            )
            try {
                val s = fixture.viewModel.uiState.value
                assertEquals(CaptureMode.VIDEO, s.captureMode)
                assertEquals(LensType.WIDE, s.activeLens)
                assertEquals(PresetTab.ANALOG, s.activePresetTab)
                assertEquals(FlashMode.ON, s.flashMode)
                assertEquals(TimerOption.TEN_SEC, s.timerOption)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun `selectLens is ignored while recording active video`() =
        runTest(mainDispatcherRule.dispatcher) {
            val fixture = Fixture()
            try {
                fixture.viewModel.setCaptureMode(CaptureMode.VIDEO)
                fixture.viewModel.toggleVideoRecording(hasAudioPermission = true)
                runCurrent()
                assertTrue(fixture.viewModel.uiState.value.isRecordingVideo)

                fixture.viewModel.selectLens(LensType.ULTRAWIDE)
                assertEquals(LensType.WIDE, fixture.viewModel.uiState.value.activeLens)

                fixture.viewModel.toggleVideoRecording(hasAudioPermission = false)
                runCurrent()
            } finally {
                fixture.close()
            }
        }
}
