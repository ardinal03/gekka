package com.aex.gekka.ui.camera

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ElapsedClock
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.di.ThermalStateSource
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.camera.ExposureBiasPolicy
import com.aex.gekka.domain.camera.PhotoSceneBoostPolicy
import com.aex.gekka.domain.di.ApplicationScope
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.model.ThermalPolicyResolver
import com.aex.gekka.domain.model.TimerOption
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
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
import com.aex.gekka.domain.util.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * Pure Clean Architecture ViewModel consuming ONLY `:domain` contracts and Use Cases.
 * Coordinates [CameraPresetController], [CameraPhotoCaptureController], [CameraVideoController],
 * and [SavedStateHandle] process-death restoration.
 */
@HiltViewModel
class CameraViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val deviceIdentity: DeviceIdentity,
    private val cameraGateway: CameraGateway,
    private val mediaRepository: MediaRepository,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    toggleFavoritePreset: ToggleFavoritePresetUseCase,
    saveCustomPreset: SaveCustomPresetUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val evaluateSmartHint: EvaluateSmartHintUseCase,
    private val applyPresetToCamera: ApplyPresetToCameraUseCase,
    developCapturedJpeg: DevelopCapturedJpegUseCase,
    private val backgroundDevelopQueue: BackgroundDevelopQueue,
    private val thermalStateSource: ThermalStateSource,
    audioFeedback: CameraAudioFeedback,
    startVideoRecording: StartVideoRecordingUseCase,
    stopVideoRecording: StopVideoRecordingUseCase,
    pauseVideoRecording: PauseVideoRecordingUseCase,
    resumeVideoRecording: ResumeVideoRecordingUseCase,
    saveVideoSnapshot: SaveVideoSnapshotUseCase,
    private val supportedVideoQualities: List<@JvmSuppressWildcards VideoQualityOption>,
    videoRecordingStateFlow: StateFlow<@JvmSuppressWildcards VideoRecordingState>,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    @ApplicationScope teardownScope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val elapsedClock: ElapsedClock
) : ViewModel() {

    private var signatureFrameConfig = SignatureFrameConfig(enabled = false)
    private var videoQualityOption = VideoQualityOption.UHD_4K_30
    private var lastBackLens: LensType = restoreEnum<LensType>(KEY_ACTIVE_LENS)
        ?.takeIf { it != LensType.FRONT } ?: LensType.WIDE

    @Volatile
    private var deviceRotationDegrees: Int = 0

    @Volatile
    private var activeFullAspectRatio: Float? = null
    private var lastFlipTimestampMs: Long = 0L
    private var feedbackSeq: Long = 0L
    private var swipeBannerSeq: Long = 0L
    private var volumeShutterSeq: Long = 0L
    private var pausedFlipWatchdogJob: Job? = null
    private var thumbnailLoadJob: Job? = null

    @Volatile
    private var pendingPauseStop: Boolean = false

    @Volatile
    private var currentThermalLevel: ThermalLevel = ThermalLevel.NORMAL
    private var hasShownSevereThermalFeedback: Boolean = false

    private val restoredCaptureMode: CaptureMode =
        restoreEnum<CaptureMode>(KEY_CAPTURE_MODE) ?: CaptureMode.PHOTO
    private val restoredLens: LensType =
        restoreEnum<LensType>(KEY_ACTIVE_LENS) ?: LensType.WIDE
    private val restoredPresetTab: PresetTab =
        restoreEnum<PresetTab>(KEY_ACTIVE_PRESET_TAB) ?: PresetTab.DAILY_PICKS
    private val restoredFlashMode: FlashMode =
        restoreEnum<FlashMode>(KEY_FLASH_MODE) ?: FlashMode.OFF
    private val restoredTimerOption: TimerOption =
        restoreEnum<TimerOption>(KEY_TIMER_OPTION) ?: TimerOption.OFF
    private val restoredSceneBoost: PhotoSceneBoost =
        restoreEnum<PhotoSceneBoost>(KEY_SCENE_BOOST) ?: PhotoSceneBoost.STANDARD
    private val restoredProMode: Boolean =
        savedStateHandle.get<Boolean>(KEY_PRO_MODE_ENABLED) ?: false

    private val _uiState = MutableStateFlow(
        CameraUiState(
            deviceIdentity = deviceIdentity,
            preset = PresetUiSlice(
                activePresetTab = restoredPresetTab,
                resolvedGrade = resolveShaderGrade(
                    BuiltInPresets.DEFAULT,
                    SimpleTweak.DEFAULT,
                    BuiltInPresets.DEFAULT.defaultOpticalFx
                )
            ),
            optics = OpticsUiSlice(
                activeLens = restoredLens,
                proModeEnabled = restoredProMode,
                proOverrides = ProOverrides(enabled = restoredProMode)
            ),
            capture = CaptureUiSlice(
                captureMode = restoredCaptureMode,
                flashMode = restoredFlashMode,
                timerOption = restoredTimerOption,
                activeSceneBoost = restoredSceneBoost
            ),
            video = VideoUiSlice(
                supportedVideoQualities = supportedVideoQualities
                    .ifEmpty { listOf(VideoQualityOption.FHD_1080_30) }.toImmutableList(),
                videoQuality = resolveSupportedVideoQuality(
                    VideoQualityOption.UHD_4K_30,
                    supportedVideoQualities
                )
            ),
            overlay = OverlayUiSlice(
                showStandardModeBanner = deviceIdentity.isStandardFallback
            )
        )
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val cameraSessionToken: Long = cameraGateway.acquireSessionToken()

    private val photoCaptureController = CameraPhotoCaptureController(
        uiState = _uiState,
        deviceIdentity = deviceIdentity,
        cameraGateway = cameraGateway,
        mediaRepository = mediaRepository,
        developCapturedJpeg = developCapturedJpeg,
        backgroundDevelopQueue = backgroundDevelopQueue,
        audioFeedback = audioFeedback,
        ioDispatcher = ioDispatcher,
        viewModelScope = viewModelScope,
        host = object : CameraPhotoCaptureController.Host {
            override val signatureFrameConfig: SignatureFrameConfig get() = this@CameraViewModel.signatureFrameConfig
            override val activeFullAspectRatio: Float? get() = this@CameraViewModel.activeFullAspectRatio
            override val currentThermalLevel: ThermalLevel get() = this@CameraViewModel.currentThermalLevel
            override val pendingPauseStop: Boolean get() = this@CameraViewModel.pendingPauseStop
            override fun nextFeedbackId(): Long = ++feedbackSeq
        }
    )

    private val videoController = CameraVideoController(
        uiState = _uiState,
        cameraGateway = cameraGateway,
        mediaRepository = mediaRepository,
        updateAppSettings = updateAppSettings,
        audioFeedback = audioFeedback,
        startVideoRecording = startVideoRecording,
        stopVideoRecording = stopVideoRecording,
        pauseVideoRecording = pauseVideoRecording,
        resumeVideoRecording = resumeVideoRecording,
        saveVideoSnapshot = saveVideoSnapshot,
        videoRecordingStateFlow = videoRecordingStateFlow,
        elapsedClock = elapsedClock,
        ioDispatcher = ioDispatcher,
        viewModelScope = viewModelScope,
        teardownScope = teardownScope,
        host = object : CameraVideoController.Host {
            override val deviceRotationDegrees: Int get() = this@CameraViewModel.deviceRotationDegrees
            override val videoQualityOption: VideoQualityOption get() = this@CameraViewModel.videoQualityOption
            override val pendingPauseStop: Boolean get() = this@CameraViewModel.pendingPauseStop
            override fun nextFeedbackId(): Long = ++feedbackSeq
            override fun recomputePowerPolicy() = this@CameraViewModel.recomputePowerPolicy()
            override fun syncCameraTargetVideoFps() = this@CameraViewModel.syncCameraTargetVideoFps()
            override fun refreshLastPhotoThumbnail(explicitUri: MediaUri?) =
                this@CameraViewModel.refreshLastPhotoThumbnail(explicitUri)
            override fun cancelCountdown(): Boolean = photoCaptureController.cancelCountdown()
            override fun startCountdownForVideo(seconds: Int, onFinished: () -> Unit) =
                photoCaptureController.startCountdownForVideo(seconds, onFinished)
        }
    )

    private val presetController = CameraPresetController(
        uiState = _uiState,
        deviceIdentity = deviceIdentity,
        updateAppSettings = updateAppSettings,
        toggleFavoritePreset = toggleFavoritePreset,
        saveCustomPreset = saveCustomPreset,
        resolveShaderGrade = resolveShaderGrade,
        evaluateSmartHint = evaluateSmartHint,
        applyPresetToCamera = applyPresetToCamera,
        galleryPreviewFacade = galleryPreviewFacade,
        ioDispatcher = ioDispatcher,
        viewModelScope = viewModelScope,
        host = object : CameraPresetController.Host {
            override fun nextFeedbackId(): Long = ++feedbackSeq
            override fun nextSwipeBannerId(): Long = ++swipeBannerSeq
            override fun onLastBackLensUpdated(lens: LensType) { lastBackLens = lens }
            override fun onActivePresetTabPersisted(tab: PresetTab) {
                savedStateHandle[KEY_ACTIVE_PRESET_TAB] = tab.name
            }
            override fun syncCameraTargetVideoFps() = this@CameraViewModel.syncCameraTargetVideoFps()
            override fun dismissSwipeWhisper() = this@CameraViewModel.dismissSwipeWhisper()
        }
    )

    init {
        if (restoredCaptureMode == CaptureMode.VIDEO) {
            cameraGateway.setVideoMode(true)
        }
        if (restoredFlashMode != FlashMode.OFF) {
            cameraGateway.setFlashMode(restoredFlashMode)
        }
        probeHardwareCapabilities()
        observeCatalogAndSettings()
        observeCameraErrors()
        videoController.observeRecorderErrors()
        observeSceneHints()
        observeBackgroundDevelop()
        observeThermalPower()
        refreshLastPhotoThumbnail()
    }

    private inline fun <reified T : Enum<T>> restoreEnum(key: String): T? {
        val raw = savedStateHandle.get<String>(key) ?: return null
        return runCatching { enumValueOf<T>(raw) }.getOrNull()
    }

    private fun observeCameraErrors() {
        viewModelScope.launch {
            cameraGateway.sessionState.collect { session ->
                if (session is CameraSessionState.Error && !pendingPauseStop) {
                    _uiState.update {
                        it.copy(
                            overlay = it.overlay.copy(
                                feedback = CameraFeedback.CameraUnavailable,
                                feedbackId = ++feedbackSeq
                            )
                        )
                    }
                }
            }
        }
    }

    fun onCameraPermissionGranted() {
        probeHardwareCapabilities()
        val state = _uiState.value
        val applied = applyPresetToCamera.applyWithResult(
            preset = state.activePreset,
            currentLens = state.activeLens,
            deviceIdentity = deviceIdentity,
            respectPreferredLens = false,
            forceAutoExtension = state.captureMode == CaptureMode.VIDEO,
            extensionOverride = state.activeSceneBoost.extensionMode
        )
        presetController.hasAppliedInitialPreset = true
        _uiState.update {
            it.copy(
                optics = it.optics.copy(
                    exposureOffset = applied.baselineEvSteps,
                    baselineExposureOffset = applied.baselineEvSteps
                )
            )
        }
    }

    fun onHostResumed() {
        pendingPauseStop = false
        thermalStateSource.start()
        if (cameraGateway.capabilities.value.backCameraId == null) {
            probeHardwareCapabilities()
        }
        refreshLastPhotoThumbnail()
    }

    private fun observeBackgroundDevelop() {
        viewModelScope.launch {
            backgroundDevelopQueue.pendingCount.collect { count ->
                _uiState.update { it.copy(capture = it.capture.copy(pendingDevelopCount = count)) }
            }
        }
        viewModelScope.launch {
            backgroundDevelopQueue.results.collect { result ->
                _uiState.update {
                    it.copy(
                        capture = it.capture.copy(
                            lastSavedUri = result.savedUri ?: it.capture.lastSavedUri
                        ),
                        overlay = it.overlay.copy(
                            feedback = if (result.succeeded) CameraFeedback.PhotoSaved else CameraFeedback.CaptureFailed,
                            feedbackId = ++feedbackSeq
                        )
                    )
                }
                result.savedUri?.let { uri -> refreshLastPhotoThumbnail(uri) }
            }
        }
    }

    private fun observeThermalPower() {
        viewModelScope.launch {
            thermalStateSource.thermalLevel.collect { level ->
                currentThermalLevel = level
                if (level == ThermalLevel.SEVERE && !hasShownSevereThermalFeedback) {
                    hasShownSevereThermalFeedback = true
                    _uiState.update {
                        it.copy(
                            overlay = it.overlay.copy(
                                feedback = CameraFeedback.ThermalThrottle,
                                feedbackId = ++feedbackSeq
                            )
                        )
                    }
                } else if (level == ThermalLevel.NORMAL) {
                    hasShownSevereThermalFeedback = false
                }
                recomputePowerPolicy()
            }
        }
    }

    private fun recomputePowerPolicy() {
        val nextPolicy = ThermalPolicyResolver.resolve(
            thermalLevel = currentThermalLevel,
            isRecordingVideo = _uiState.value.isRecordingVideo
        )
        _uiState.update { state ->
            if (state.powerPolicy == nextPolicy) state else state.copy(powerPolicy = nextPolicy)
        }
    }

    private fun probeHardwareCapabilities() {
        val caps = cameraGateway.probeCapabilities(deviceIdentity)
        val minZ = caps.minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val maxZ = caps.maxZoomRatio.takeIf { it.isFinite() && it >= minZ }?.coerceAtMost(10.0f) ?: minZ
        val activePreset = _uiState.value.activePreset
        val defaultEv = ExposureBiasPolicy.computeDefaultEvSteps(
            extensionMode = activePreset.hardware.preferredExtension,
            presetEvOffset = activePreset.hardware.cameraEvOffset,
            stepEv = caps.exposureCompStepEv,
            evRange = caps.exposureCompRange
        )
        _uiState.update { state ->
            val availableBoosts = PhotoSceneBoostPolicy.availableBoosts(
                supportedExtensions = caps.supportedExtensions,
                captureMode = state.captureMode,
                flashMode = state.flashMode,
                hasManualProOverrides = hasManualProOverrides(state.proOverrides),
                activeLens = state.activeLens,
                supportsRawSensor = caps.supportsRawSensor
            )
            val resolvedBoost = PhotoSceneBoostPolicy.resolveEffectiveBoost(
                requested = state.activeSceneBoost,
                available = availableBoosts
            )
            savedStateHandle[KEY_SCENE_BOOST] = resolvedBoost.name
            state.copy(
                optics = state.optics.copy(
                    availableBackLenses = caps.availableBackLenses.toImmutableList(),
                    hasFrontCamera = caps.hasFrontCamera,
                    hasBackFlashUnit = caps.hasBackFlashUnit,
                    minZoomRatio = minZ,
                    maxZoomRatio = maxZ,
                    exposureOffset = defaultEv,
                    baselineExposureOffset = defaultEv,
                    evRange = caps.exposureCompRange,
                    isoRange = caps.isoRange,
                    shutterRangeNanos = caps.shutterRangeNanos,
                    maxFocusDiopters = caps.maxFocusDiopters
                ),
                capture = state.capture.copy(
                    availableSceneBoosts = availableBoosts.toImmutableList(),
                    activeSceneBoost = resolvedBoost
                )
            )
        }
    }

    private fun observeCatalogAndSettings() {
        viewModelScope.launch {
            combine(observePresets(), observeAppSettings()) { presetList, settings ->
                presetList to settings
            }.collect { (presetList, settings) ->
                signatureFrameConfig = settings.signatureFrame
                val effectiveVideoQuality = resolveSupportedVideoQuality(
                    requested = settings.videoQuality,
                    supported = supportedVideoQualities
                )
                videoQualityOption = effectiveVideoQuality

                var resolvedActive: CameraPreset = BuiltInPresets.DEFAULT
                var proToApply = ProOverrides(enabled = false)
                var presetChanged = false

                _uiState.update { state ->
                    val currentStillExists = presetList.firstOrNull { it.id == state.activePreset.id }
                    val restoredFromSettings = if (!presetController.hasUserSelectedPreset) {
                        presetList.firstOrNull { it.id == settings.lastSelectedPresetId }
                    } else {
                        null
                    }
                    val nextActive = restoredFromSettings
                        ?: currentStillExists
                        ?: presetList.firstOrNull()
                        ?: BuiltInPresets.DEFAULT

                    presetChanged = nextActive.id != state.activePreset.id
                    val nextTweak = if (presetChanged) SimpleTweak.DEFAULT else state.tweak
                    val baseOpticalFx = if (presetChanged) nextActive.defaultOpticalFx else state.opticalFx
                    val nextOpticalFx = baseOpticalFx.copy(dateStampEnabled = settings.dateStampEnabled)
                    val nextTab = if (state.activePresetTab == PresetTab.CUSTOM &&
                        PresetTab.CUSTOM !in PresetTab.visibleTabs(presetList)
                    ) {
                        PresetTab.DAILY_PICKS
                    } else {
                        state.activePresetTab
                    }
                    savedStateHandle[KEY_ACTIVE_PRESET_TAB] = nextTab.name
                    savedStateHandle[KEY_PRO_MODE_ENABLED] = settings.proModeEnabled
                    resolvedActive = nextActive
                    proToApply = if (settings.proModeEnabled) {
                        state.proOverrides.copy(enabled = true)
                    } else {
                        ProOverrides(enabled = false)
                    }

                    state.copy(
                        preset = state.preset.copy(
                            presets = presetList.toImmutableList(),
                            activePreset = nextActive,
                            activePresetTab = nextTab,
                            tweak = nextTweak,
                            opticalFx = nextOpticalFx,
                            resolvedGrade = if (!presetChanged && presetController.pendingAtomicLutCommit) {
                                state.resolvedGrade
                            } else {
                                resolveShaderGrade(nextActive, nextTweak, nextOpticalFx)
                            }
                        ),
                        optics = state.optics.copy(
                            proModeEnabled = settings.proModeEnabled,
                            proOverrides = proToApply
                        ),
                        capture = state.capture.copy(
                            photoAspectRatio = settings.photoAspectRatio,
                            signatureFrame = settings.signatureFrame
                        ),
                        video = state.video.copy(
                            videoQuality = effectiveVideoQuality,
                            videoStabilizationEnabled = settings.videoStabilizationEnabled,
                            recordVideoAudio = settings.recordVideoAudio
                        ),
                        overlay = state.overlay.copy(
                            gridEnabled = settings.gridEnabled,
                            cameraSoundEnabled = settings.cameraSoundEnabled,
                            mirrorFrontCamera = settings.mirrorFrontCamera,
                            keepOriginalPhoto = settings.keepOriginalPhoto,
                            saveOrganicDng = settings.saveOrganicDng,
                            showStandardModeBanner = deviceIdentity.isStandardFallback &&
                                !settings.standardModeBannerDismissed,
                            showSwipeWhisper = !settings.hasSeenSwipeHint
                        )
                    )
                }

                cameraGateway.setProOverrides(proToApply)
                cameraGateway.setVideoStabilizationEnabled(settings.videoStabilizationEnabled)
                val postSettingsState = _uiState.value
                val availableBoosts = PhotoSceneBoostPolicy.availableBoosts(
                    supportedExtensions = cameraGateway.capabilities.value.supportedExtensions,
                    captureMode = postSettingsState.captureMode,
                    flashMode = postSettingsState.flashMode,
                    hasManualProOverrides = hasManualProOverrides(proToApply),
                    activeLens = postSettingsState.activeLens,
                    supportsRawSensor = cameraGateway.capabilities.value.supportsRawSensor
                )
                val resolvedBoost = PhotoSceneBoostPolicy.resolveEffectiveBoost(
                    requested = postSettingsState.activeSceneBoost,
                    available = availableBoosts
                )
                val boostChanged = resolvedBoost != postSettingsState.activeSceneBoost
                if (availableBoosts != postSettingsState.availableSceneBoosts || boostChanged) {
                    savedStateHandle[KEY_SCENE_BOOST] = resolvedBoost.name
                    _uiState.update {
                        it.copy(
                            capture = it.capture.copy(
                                availableSceneBoosts = availableBoosts.toImmutableList(),
                                activeSceneBoost = resolvedBoost
                            )
                        )
                    }
                    cameraGateway.setOrganicRawEnabled(resolvedBoost == PhotoSceneBoost.ORGANIC)
                }
                if ((presetChanged || !presetController.hasAppliedInitialPreset || boostChanged) &&
                    !_uiState.value.isRecordingVideo
                ) {
                    presetController.hasAppliedInitialPreset = true
                    val applied = applyPresetToCamera.applyWithResult(
                        preset = resolvedActive,
                        currentLens = _uiState.value.activeLens,
                        deviceIdentity = deviceIdentity,
                        respectPreferredLens = false,
                        forceAutoExtension = _uiState.value.captureMode == CaptureMode.VIDEO,
                        extensionOverride = resolvedBoost.extensionMode
                    )
                    _uiState.update { state ->
                        val tabHasPreset = state.activePresetTab.filterPresets(state.presets)
                            .any { it.id == resolvedActive.id }
                        val nextTab = if (tabHasPreset) {
                            state.activePresetTab
                        } else {
                            PresetTab.tabForPreset(resolvedActive)
                        }
                        savedStateHandle[KEY_ACTIVE_PRESET_TAB] = nextTab.name
                        state.copy(
                            preset = state.preset.copy(activePresetTab = nextTab),
                            optics = state.optics.copy(
                                exposureOffset = applied.baselineEvSteps,
                                baselineExposureOffset = applied.baselineEvSteps
                            )
                        )
                    }
                }
                syncCameraTargetVideoFps()
                presetController.ensureLutHydrated(resolvedActive.lutAssetPath)
            }
        }
    }

    private fun observeSceneHints() {
        viewModelScope.launch {
            cameraGateway.sceneMetrics.collect { metrics ->
                val state = _uiState.value
                if (state.isCapturing ||
                    state.isRecordingVideo ||
                    state.activeLens == LensType.FRONT ||
                    state.activeHint?.action == SmartHintAction.EnableFlash
                ) {
                    return@collect
                }
                val caps = cameraGateway.capabilities.value
                val allowExtensionHints = state.captureMode == CaptureMode.PHOTO &&
                    state.flashMode == FlashMode.OFF &&
                    !hasManualProOverrides(state.proOverrides)
                val hint = evaluateSmartHint(
                    metrics = metrics,
                    activePreset = state.activePreset,
                    availableLenses = caps.allAvailableLenses,
                    nowMs = elapsedClock.elapsedRealtimeMs(),
                    supportedExtensions = if (allowExtensionHints) caps.supportedExtensions else emptySet(),
                    activeSceneBoost = state.activeSceneBoost
                )
                if (hint != null) {
                    _uiState.update { it.copy(overlay = it.overlay.copy(activeHint = hint)) }
                }
            }
        }
    }

    fun selectPresetTab(tab: PresetTab) = presetController.selectPresetTab(tab)

    fun onLookDrawerSnapshotCaptured(rawSnapshot: Bitmap?) =
        presetController.onLookDrawerSnapshotCaptured(rawSnapshot)

    fun cycleSceneBoost() {
        val state = _uiState.value
        if (state.isRecordingVideo || state.isCapturing) return
        val next = PhotoSceneBoostPolicy.nextBoost(state.activeSceneBoost, state.availableSceneBoosts)
        setSceneBoost(next)
    }

    fun setSceneBoost(boost: PhotoSceneBoost) {
        val state = _uiState.value
        if (state.isRecordingVideo || state.isCapturing) return
        val effective = PhotoSceneBoostPolicy.resolveEffectiveBoost(boost, state.availableSceneBoosts)
        if (effective == state.activeSceneBoost) return
        val applied = applyPresetToCamera.applyWithResult(
            preset = state.activePreset,
            currentLens = state.activeLens,
            deviceIdentity = deviceIdentity,
            respectPreferredLens = false,
            forceAutoExtension = state.captureMode == CaptureMode.VIDEO,
            extensionOverride = effective.extensionMode
        )
        cameraGateway.setOrganicRawEnabled(effective == PhotoSceneBoost.ORGANIC)
        savedStateHandle[KEY_SCENE_BOOST] = effective.name
        _uiState.update {
            it.copy(
                capture = it.capture.copy(activeSceneBoost = effective),
                optics = it.optics.copy(
                    exposureOffset = applied.baselineEvSteps,
                    baselineExposureOffset = applied.baselineEvSteps
                )
            )
        }
    }

    private fun hasManualProOverrides(overrides: ProOverrides): Boolean =
        overrides.enabled && (
            overrides.iso != null ||
                overrides.shutterTimeNanos != null ||
                overrides.manualFocusDiopters != null ||
                overrides.whiteBalanceKelvin != null
            )

    private fun syncSceneBoostAvailability(notifyOnReset: Boolean) {
        val state = _uiState.value
        val available = PhotoSceneBoostPolicy.availableBoosts(
            supportedExtensions = cameraGateway.capabilities.value.supportedExtensions,
            captureMode = state.captureMode,
            flashMode = state.flashMode,
            hasManualProOverrides = hasManualProOverrides(state.proOverrides),
            activeLens = state.activeLens,
            supportsRawSensor = cameraGateway.capabilities.value.supportsRawSensor
        )
        val resolved = PhotoSceneBoostPolicy.resolveEffectiveBoost(state.activeSceneBoost, available)
        val wasActiveBoostReset = resolved == PhotoSceneBoost.STANDARD &&
            state.activeSceneBoost != PhotoSceneBoost.STANDARD
        if (available == state.availableSceneBoosts && resolved == state.activeSceneBoost) return
        cameraGateway.setOrganicRawEnabled(resolved == PhotoSceneBoost.ORGANIC)
        savedStateHandle[KEY_SCENE_BOOST] = resolved.name
        val applied = if (!state.isRecordingVideo && wasActiveBoostReset) {
            applyPresetToCamera.applyWithResult(
                preset = state.activePreset,
                currentLens = state.activeLens,
                deviceIdentity = deviceIdentity,
                respectPreferredLens = false,
                forceAutoExtension = state.captureMode == CaptureMode.VIDEO,
                extensionOverride = resolved.extensionMode
            )
        } else {
            null
        }
        _uiState.update { current ->
            current.copy(
                capture = current.capture.copy(
                    availableSceneBoosts = available.toImmutableList(),
                    activeSceneBoost = resolved
                ),
                optics = current.optics.copy(
                    exposureOffset = applied?.baselineEvSteps ?: current.exposureOffset,
                    baselineExposureOffset = applied?.baselineEvSteps ?: current.baselineExposureOffset
                ),
                overlay = current.overlay.copy(
                    feedback = if (notifyOnReset && wasActiveBoostReset) {
                        CameraFeedback.SceneBoostReset
                    } else {
                        current.feedback
                    },
                    feedbackId = if (notifyOnReset && wasActiveBoostReset) {
                        ++feedbackSeq
                    } else {
                        current.feedbackId
                    }
                )
            )
        }
    }

    fun selectPreset(preset: CameraPreset, respectPreferredLens: Boolean = false) =
        presetController.selectPreset(preset, respectPreferredLens)

    fun cycleGrainLevel() = presetController.updateOpticalFx { it.copy(grain = it.grain.next()) }

    fun toggleGlow() = presetController.updateOpticalFx { it.copy(glowEnabled = !it.glowEnabled) }

    fun cyclePresetBySwipe(direction: Int) = presetController.cyclePresetBySwipe(direction)

    fun clearPresetSwipeBanner() = presetController.clearPresetSwipeBanner()

    fun toggleFavorite(presetId: String) = presetController.toggleFavorite(presetId)

    fun selectLens(lens: LensType) {
        val current = _uiState.value
        if (current.isCapturing || (current.isRecordingVideo && !current.isVideoPaused) || current.isTransitioningVideo) {
            return
        }
        if (lens != LensType.FRONT) lastBackLens = lens
        savedStateHandle[KEY_ACTIVE_LENS] = lens.name
        val shouldClearVideoTorch = lens == LensType.FRONT &&
            current.captureMode == CaptureMode.VIDEO &&
            current.flashMode != FlashMode.OFF
        if (shouldClearVideoTorch) {
            cameraGateway.setFlashMode(FlashMode.OFF)
            savedStateHandle[KEY_FLASH_MODE] = FlashMode.OFF.name
        }
        cameraGateway.setLens(lens)
        val snapZoom = if (lens == LensType.FRONT) 1.0f else lens.nominalZoom
        _uiState.update {
            it.copy(
                optics = it.optics.copy(
                    activeLens = lens,
                    currentZoomRatio = snapZoom.coerceIn(it.minZoomRatio, it.maxZoomRatio),
                    isAeAfLocked = false
                ),
                capture = it.capture.copy(
                    flashMode = if (shouldClearVideoTorch) FlashMode.OFF else it.flashMode
                ),
                overlay = it.overlay.copy(activeHint = null)
            )
        }
        syncSceneBoostAvailability(notifyOnReset = true)
    }

    fun onPinchZoomBy(zoomFactor: Float) {
        val state = _uiState.value
        if (state.activeLens == LensType.FRONT || !zoomFactor.isFinite() || zoomFactor <= 0f) return
        setAbsoluteZoomRatio(state.currentZoomRatio * zoomFactor)
    }

    fun setAbsoluteZoomRatio(targetZoom: Float) {
        val state = _uiState.value
        if (state.activeLens == LensType.FRONT || !targetZoom.isFinite() || targetZoom <= 0f) return
        val nextZoom = targetZoom.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        if (kotlin.math.abs(nextZoom - state.currentZoomRatio) < 0.002f) return
        cameraGateway.setZoomRatio(nextZoom)
        val nearestLens = state.availableBackLenses.minByOrNull {
            kotlin.math.abs(it.nominalZoom - nextZoom)
        } ?: state.activeLens
        val isBusy = state.isCapturing || (state.isRecordingVideo && !state.isVideoPaused) || state.isTransitioningVideo
        val lensChanged = nearestLens != state.activeLens && !isBusy
        val effectiveLens = if (lensChanged) nearestLens else state.activeLens
        if (lensChanged) {
            lastBackLens = effectiveLens
            savedStateHandle[KEY_ACTIVE_LENS] = effectiveLens.name
        }
        _uiState.update {
            it.copy(
                optics = it.optics.copy(
                    currentZoomRatio = nextZoom,
                    activeLens = effectiveLens
                )
            )
        }
        if (lensChanged) {
            syncSceneBoostAvailability(notifyOnReset = true)
        }
    }

    fun setExposureOffsetSteps(steps: Int) {
        val state = _uiState.value
        val clamped = steps.coerceIn(state.evRange)
        if (clamped == state.exposureOffset) return
        cameraGateway.setExposureOffset(clamped)
        _uiState.update { it.copy(optics = it.optics.copy(exposureOffset = clamped)) }
    }

    fun canFlipCamera(): Boolean {
        val state = _uiState.value
        val now = elapsedClock.elapsedRealtimeMs()
        val recordingAllowsFlip = !state.isRecordingVideo || state.isVideoPaused
        return state.hasFrontCamera &&
            recordingAllowsFlip &&
            !state.isFlippingCameraWhilePaused &&
            !state.isTransitioningVideo &&
            !state.isCapturing &&
            (lastFlipTimestampMs == 0L || (now - lastFlipTimestampMs) >= FLIP_COOLDOWN_MS)
    }

    fun flipCamera(): Boolean {
        if (!canFlipCamera()) return false
        lastFlipTimestampMs = elapsedClock.elapsedRealtimeMs()
        val state = _uiState.value
        if (state.isRecordingVideo && state.isVideoPaused) {
            _uiState.update {
                it.copy(
                    video = it.video.copy(isFlippingCameraWhilePaused = true),
                    optics = it.optics.copy(isAeAfLocked = false)
                )
            }
            pausedFlipWatchdogJob?.cancel()
            pausedFlipWatchdogJob = viewModelScope.launch {
                delay(PAUSED_FLIP_SETTLE_TIMEOUT_MS.milliseconds)
                _uiState.update { it.copy(video = it.video.copy(isFlippingCameraWhilePaused = false)) }
            }
        }
        selectLens(if (state.activeLens == LensType.FRONT) lastBackLens else LensType.FRONT)
        return true
    }

    fun onCameraFlipSettled() {
        pausedFlipWatchdogJob?.cancel()
        pausedFlipWatchdogJob = null
        if (_uiState.value.isFlippingCameraWhilePaused) {
            _uiState.update { it.copy(video = it.video.copy(isFlippingCameraWhilePaused = false)) }
        }
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecordingVideo || _uiState.value.isCapturing) return
        if (_uiState.value.captureMode == mode) return
        val enteringVideo = mode == CaptureMode.VIDEO
        val prevFlash = _uiState.value.flashMode
        val nextFlash = when {
            enteringVideo && (_uiState.value.activeLens == LensType.FRONT || prevFlash != FlashMode.ON) -> FlashMode.OFF
            !enteringVideo && prevFlash == FlashMode.ON -> FlashMode.OFF
            else -> prevFlash
        }
        cameraGateway.setVideoMode(enteringVideo)
        cameraGateway.unlockAeAf()
        if (nextFlash != prevFlash) {
            cameraGateway.setFlashMode(nextFlash)
        }
        savedStateHandle[KEY_CAPTURE_MODE] = mode.name
        savedStateHandle[KEY_FLASH_MODE] = nextFlash.name
        _uiState.update {
            it.copy(
                capture = it.capture.copy(captureMode = mode, flashMode = nextFlash),
                optics = it.optics.copy(isAeAfLocked = false),
                overlay = it.overlay.copy(isQuickTrayOpen = false, activeHint = null)
            )
        }
        val current = _uiState.value
        val applied = applyPresetToCamera.applyWithResult(
            preset = current.activePreset,
            currentLens = current.activeLens,
            deviceIdentity = deviceIdentity,
            respectPreferredLens = false,
            forceAutoExtension = mode == CaptureMode.VIDEO,
            extensionOverride = if (mode == CaptureMode.VIDEO) {
                ExtensionMode.AUTO
            } else {
                current.activeSceneBoost.extensionMode
            }
        )
        _uiState.update {
            it.copy(
                optics = it.optics.copy(
                    exposureOffset = applied.baselineEvSteps,
                    baselineExposureOffset = applied.baselineEvSteps
                )
            )
        }
        syncSceneBoostAvailability(notifyOnReset = false)
        syncCameraTargetVideoFps()
    }

    fun toggleQuickTray() {
        if (_uiState.value.isRecordingVideo || _uiState.value.isCapturing) return
        _uiState.update {
            it.copy(
                overlay = it.overlay.copy(
                    isQuickTrayOpen = !it.isQuickTrayOpen,
                    isLookDrawerOpen = false
                )
            )
        }
    }

    fun closeQuickTray() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isQuickTrayOpen = false))
    }

    fun toggleLookDrawer() {
        val willOpen = !_uiState.value.isLookDrawerOpen
        if (!willOpen) {
            presetController.clearLookDrawerCache()
        }
        _uiState.update {
            it.copy(
                overlay = it.overlay.copy(
                    isLookDrawerOpen = willOpen,
                    isQuickTrayOpen = false
                )
            )
        }
    }

    fun closeLookDrawer() {
        presetController.clearLookDrawerCache()
        _uiState.update { it.copy(overlay = it.overlay.copy(isLookDrawerOpen = false)) }
    }

    fun toggleGrid() {
        updateAppSettings { it.copy(gridEnabled = !it.gridEnabled) }
    }

    fun setPhotoAspectRatio(ratio: PhotoAspectRatio) {
        updateAppSettings { settings ->
            if (settings.photoAspectRatio == ratio) settings else settings.copy(photoAspectRatio = ratio)
        }
    }

    fun setVideoQuality(quality: VideoQualityOption) {
        updateAppSettings { settings ->
            if (settings.videoQuality == quality) settings else settings.copy(videoQuality = quality)
        }
    }

    fun setFlashMode(mode: FlashMode) {
        if (_uiState.value.isRecordingVideo) return
        if (_uiState.value.flashMode == mode) return
        cameraGateway.setFlashMode(mode)
        savedStateHandle[KEY_FLASH_MODE] = mode.name
        _uiState.update { state ->
            val clearedHint = if (mode != FlashMode.OFF && state.activeHint?.action == SmartHintAction.EnableFlash) {
                null
            } else {
                state.activeHint
            }
            state.copy(
                capture = state.capture.copy(flashMode = mode),
                overlay = state.overlay.copy(activeHint = clearedHint)
            )
        }
        syncSceneBoostAvailability(notifyOnReset = mode != FlashMode.OFF)
    }

    fun toggleVideoTorch() {
        val state = _uiState.value
        if (state.captureMode != CaptureMode.VIDEO || state.activeLens == LensType.FRONT || !state.hasBackFlashUnit) return
        val next = if (state.flashMode == FlashMode.ON) FlashMode.OFF else FlashMode.ON
        cameraGateway.setFlashMode(next)
        savedStateHandle[KEY_FLASH_MODE] = next.name
        _uiState.update { it.copy(capture = it.capture.copy(flashMode = next)) }
    }

    fun toggleDateStampQuick() {
        updateAppSettings { it.copy(dateStampEnabled = !it.dateStampEnabled) }
    }

    fun setTimerOption(option: TimerOption) {
        if (_uiState.value.isRecordingVideo || _uiState.value.isCapturing) return
        savedStateHandle[KEY_TIMER_OPTION] = option.name
        _uiState.update { it.copy(capture = it.capture.copy(timerOption = option)) }
    }

    fun toggleProModeQuick() {
        updateAppSettings { it.copy(proModeEnabled = !it.proModeEnabled) }
    }

    fun cycleSignatureFrameQuick() {
        updateAppSettings { settings ->
            val current = settings.signatureFrame
            val next = when {
                !current.enabled -> current.copy(enabled = true, style = SignatureFrameStyle.CLEAN_WHITE)
                current.style == SignatureFrameStyle.CLEAN_WHITE -> current.copy(
                    enabled = true,
                    style = SignatureFrameStyle.MATTE_BLACK
                )
                current.style == SignatureFrameStyle.MATTE_BLACK -> current.copy(
                    enabled = true,
                    style = SignatureFrameStyle.POLAROID
                )
                current.style == SignatureFrameStyle.POLAROID -> current.copy(
                    enabled = true,
                    style = SignatureFrameStyle.FILM_35MM
                )
                else -> current.copy(enabled = false)
            }
            settings.copy(signatureFrame = next)
        }
    }

    fun openTweakSheet() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isTweakSheetOpen = true, isQuickTrayOpen = false))
    }

    fun closeTweakSheet() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isTweakSheetOpen = false))
    }

    fun openSavePresetDialog() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isSavePresetDialogOpen = true))
    }

    fun closeSavePresetDialog() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isSavePresetDialogOpen = false))
    }

    fun openSettingsSheet() {
        if (_uiState.value.isRecordingVideo) return
        _uiState.update {
            it.copy(
                overlay = it.overlay.copy(
                    isSettingsSheetOpen = true,
                    isQuickTrayOpen = false,
                    isLookDrawerOpen = false
                )
            )
        }
    }

    fun closeSettingsSheet() = _uiState.update {
        it.copy(overlay = it.overlay.copy(isSettingsSheetOpen = false))
    }

    fun resetFineTweak() = presetController.resetFineTweak()

    fun resetTweak() = presetController.resetTweak()

    fun updateProOverrides(transform: (ProOverrides) -> ProOverrides) {
        var applied = ProOverrides()
        _uiState.update { state ->
            val updated = transform(state.proOverrides).copy(enabled = state.proModeEnabled)
            applied = updated
            state.copy(
                optics = state.optics.copy(
                    proOverrides = updated,
                    isAeAfLocked = !hasManualProOverrides(updated) && state.isAeAfLocked
                )
            )
        }
        cameraGateway.setProOverrides(applied)
        syncSceneBoostAvailability(notifyOnReset = hasManualProOverrides(applied))
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) = presetController.updateTweak(transform)

    fun confirmSaveCustomPreset(name: String) = presetController.confirmSaveCustomPreset(name)

    fun applySmartHint() {
        val state = _uiState.value
        val hint = state.activeHint ?: return
        val isBusy = state.isCapturing || (state.isRecordingVideo && !state.isVideoPaused) || state.isTransitioningVideo
        when (val action = hint.action) {
            SmartHintAction.EnableFlash -> {
                if (state.isRecordingVideo || state.activeLens == LensType.FRONT) {
                    _uiState.update { it.copy(overlay = it.overlay.copy(activeHint = null)) }
                    return
                }
                setFlashMode(FlashMode.ON)
            }
            is SmartHintAction.ApplyPreset -> {
                if (!isBusy) {
                    _uiState.value.presets.firstOrNull { it.id == action.presetId }?.let {
                        selectPreset(it, respectPreferredLens = true)
                    }
                }
            }
            is SmartHintAction.SwitchLens -> if (!isBusy) selectLens(action.lens)
            is SmartHintAction.SwitchLensAndPreset -> {
                if (!isBusy) {
                    selectLens(action.lens)
                    _uiState.value.presets.firstOrNull { it.id == action.presetId }?.let {
                        selectPreset(it, respectPreferredLens = false)
                    }
                }
            }
            is SmartHintAction.EnableSceneBoost -> setSceneBoost(action.boost)
            SmartHintAction.Acknowledge -> {
                evaluateSmartHint.dismiss(hint.id, elapsedClock.elapsedRealtimeMs())
            }
        }
        _uiState.update { it.copy(overlay = it.overlay.copy(activeHint = null)) }
    }

    fun canHandleVolumeShutter(): Boolean {
        val s = _uiState.value
        return !s.isSettingsSheetOpen &&
            !s.isSavePresetDialogOpen &&
            !s.isTweakSheetOpen
    }

    fun requestVolumeShutter() {
        if (!canHandleVolumeShutter()) return
        _uiState.update { it.copy(volumeShutterEventSeq = ++volumeShutterSeq) }
    }

    fun onVolumeShutterPressed(hasAudioPermission: Boolean) {
        if (!canHandleVolumeShutter()) return
        if (_uiState.value.captureMode == CaptureMode.PHOTO) {
            onPhotoShutterClicked()
        } else {
            toggleVideoRecording(hasAudioPermission = hasAudioPermission)
        }
    }

    fun dismissSmartHint() {
        val hint = _uiState.value.activeHint ?: return
        evaluateSmartHint.dismiss(hint.id, elapsedClock.elapsedRealtimeMs())
        _uiState.update { it.copy(overlay = it.overlay.copy(activeHint = null)) }
    }

    fun dismissStandardModeBanner() {
        updateAppSettings { it.copy(standardModeBannerDismissed = true) }
        _uiState.update { it.copy(overlay = it.overlay.copy(showStandardModeBanner = false)) }
    }

    fun dismissSwipeWhisper() {
        if (!_uiState.value.showSwipeWhisper) return
        updateAppSettings { it.copy(hasSeenSwipeHint = true) }
        _uiState.update { it.copy(overlay = it.overlay.copy(showSwipeWhisper = false)) }
    }

    fun onTapToFocus(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int = 0,
        viewportHeight: Int = 0
    ) {
        val state = _uiState.value
        val shouldResetEv = state.exposureOffset != state.baselineExposureOffset
        if (shouldResetEv) {
            cameraGateway.setExposureOffset(state.baselineExposureOffset)
        }
        if (state.isAeAfLocked || shouldResetEv) {
            _uiState.update {
                it.copy(
                    optics = it.optics.copy(
                        isAeAfLocked = false,
                        exposureOffset = it.baselineExposureOffset
                    )
                )
            }
        }
        cameraGateway.triggerTapToFocus(normalizedX, normalizedY, viewportWidth, viewportHeight)
    }

    fun onLongPressLockAeAf(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int = 0,
        viewportHeight: Int = 0
    ): Boolean {
        val state = _uiState.value
        if (hasManualProOverrides(state.proOverrides)) return false
        if (!cameraGateway.canLockAeAf()) return false
        cameraGateway.lockAeAf(normalizedX, normalizedY, viewportWidth, viewportHeight)
        _uiState.update { it.copy(optics = it.optics.copy(isAeAfLocked = true)) }
        return true
    }

    fun unlockAeAf() {
        if (!_uiState.value.isAeAfLocked) return
        cameraGateway.unlockAeAf()
        _uiState.update { it.copy(optics = it.optics.copy(isAeAfLocked = false)) }
    }

    fun setAeLockSuspendedForEvDrag(suspended: Boolean) {
        if (_uiState.value.isAeAfLocked) {
            cameraGateway.setAeLockSuspendedForEvDrag(suspended)
        }
    }

    fun cancelCountdown(): Boolean = photoCaptureController.cancelCountdown()

    fun updateFullAspectRatio(aspect: Float) {
        if (aspect.isFinite() && aspect > 0.2f) {
            activeFullAspectRatio = aspect
        }
    }

    fun onDeviceRotationChanged(degrees: Int) {
        deviceRotationDegrees = degrees
        cameraGateway.setDeviceRotationDegrees(degrees)
        _uiState.update { it.copy(deviceRotationDegrees = degrees) }
    }

    fun onPhotoShutterClicked() = photoCaptureController.onPhotoShutterClicked()

    fun setRecordVideoAudio(enabled: Boolean) = videoController.setRecordVideoAudio(enabled)

    fun toggleVideoAudio() = setRecordVideoAudio(!_uiState.value.recordVideoAudio)

    fun showFeedback(feedback: CameraFeedback) {
        _uiState.update {
            it.copy(overlay = it.overlay.copy(feedback = feedback, feedbackId = ++feedbackSeq))
        }
    }

    fun togglePauseVideoRecording() = videoController.togglePauseVideoRecording()

    fun onVideoSnapshotCaptured(rawBitmap: Bitmap?) = videoController.onVideoSnapshotCaptured(rawBitmap)

    fun markTakingVideoSnapshot(): Boolean = videoController.markTakingVideoSnapshot()

    fun toggleVideoRecording(hasAudioPermission: Boolean) =
        videoController.toggleVideoRecording(hasAudioPermission) {
            pendingPauseStop = false
        }

    fun onHostPaused() {
        pendingPauseStop = true
        thermalStateSource.stop()
        presetController.cancelThumbnailJob()
        pausedFlipWatchdogJob?.cancel()
        pausedFlipWatchdogJob = null
        if (_uiState.value.isAeAfLocked) {
            cameraGateway.unlockAeAf()
        }
        if (_uiState.value.isSelfieScreenFlashActive ||
            _uiState.value.isTakingVideoSnapshot ||
            _uiState.value.isAeAfLocked ||
            _uiState.value.isFlippingCameraWhilePaused
        ) {
            _uiState.update {
                it.copy(
                    capture = it.capture.copy(isSelfieScreenFlashActive = false),
                    video = it.video.copy(
                        isTakingVideoSnapshot = false,
                        isFlippingCameraWhilePaused = false
                    ),
                    optics = it.optics.copy(isAeAfLocked = false)
                )
            }
        }
        if (_uiState.value.captureMode == CaptureMode.VIDEO && _uiState.value.flashMode == FlashMode.ON) {
            cameraGateway.setFlashMode(FlashMode.OFF)
            savedStateHandle[KEY_FLASH_MODE] = FlashMode.OFF.name
            _uiState.update { it.copy(capture = it.capture.copy(flashMode = FlashMode.OFF)) }
        }
        if (_uiState.value.countdownSeconds > 0) {
            photoCaptureController.cancelCountdown()
        }
        if (_uiState.value.isRecordingVideo && !_uiState.value.isTransitioningVideo) {
            videoController.stopActiveRecordingAsync(useTeardownScope = true)
        }
    }

    fun clearFeedback() = _uiState.update {
        it.copy(overlay = it.overlay.copy(feedback = null))
    }

    fun peekCachedThumbnail(uri: MediaUri): Bitmap? {
        val state = _uiState.value
        return if (state.lastSavedUri == uri) state.lastPhotoThumbnail else null
    }

    override fun onCleared() {
        photoCaptureController.cancelActiveJob()
        videoController.releaseOnCleared(cameraSessionToken)
    }

    private fun syncCameraTargetVideoFps() {
        val state = _uiState.value
        if (state.isRecordingVideo) return
        val fps = if (state.captureMode == CaptureMode.VIDEO) {
            videoQualityOption.fps
        } else {
            null
        }
        cameraGateway.setTargetVideoFps(fps)
    }

    private fun refreshLastPhotoThumbnail(explicitUri: MediaUri? = null) {
        thumbnailLoadJob?.cancel()
        thumbnailLoadJob = viewModelScope.launch {
            val targetUri = explicitUri ?: runSuspendCatching {
                listGalleryPhotos(limit = 1).firstOrNull()?.uri
            }.getOrNull()
            if (targetUri == null) {
                _uiState.update {
                    it.copy(capture = it.capture.copy(lastSavedUri = null, lastPhotoThumbnail = null))
                }
                return@launch
            }
            val thumb = runSuspendCatching { galleryPreviewFacade.loadThumbnail(targetUri) }.getOrNull()
            if (!isActive) return@launch
            _uiState.update {
                it.copy(
                    capture = it.capture.copy(
                        lastSavedUri = targetUri,
                        lastPhotoThumbnail = thumb ?: it.lastPhotoThumbnail
                    )
                )
            }
        }
    }

    internal companion object {
        private const val FLIP_COOLDOWN_MS = 450L
        private const val PAUSED_FLIP_SETTLE_TIMEOUT_MS = 1_500L

        internal const val KEY_CAPTURE_MODE = "capture_mode"
        internal const val KEY_ACTIVE_LENS = "active_lens"
        internal const val KEY_ACTIVE_PRESET_TAB = "active_preset_tab"
        internal const val KEY_FLASH_MODE = "flash_mode"
        internal const val KEY_TIMER_OPTION = "timer_option"
        internal const val KEY_SCENE_BOOST = "scene_boost"
        internal const val KEY_PRO_MODE_ENABLED = "pro_mode_enabled"

        internal fun resolveSupportedVideoQuality(
            requested: VideoQualityOption,
            supported: List<VideoQualityOption>
        ): VideoQualityOption {
            if (supported.isEmpty()) return VideoQualityOption.FHD_1080_30
            if (requested in supported) return requested
            val fallbackOrder = listOf(
                VideoQualityOption.UHD_4K_30,
                VideoQualityOption.FHD_1080_60,
                VideoQualityOption.FHD_1080_30,
                VideoQualityOption.UHD_4K_60
            )
            return fallbackOrder.firstOrNull { it in supported } ?: supported.first()
        }
    }
}
