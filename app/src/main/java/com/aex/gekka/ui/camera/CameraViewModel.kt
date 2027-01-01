package com.aex.gekka.ui.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import java.io.ByteArrayOutputStream
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.di.ApplicationScope
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ElapsedClock
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.di.ThermalStateSource
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.camera.ExposureBiasPolicy
import com.aex.gekka.domain.camera.OrganicRawPolicy
import com.aex.gekka.domain.camera.PhotoSceneBoostPolicy
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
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
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.DateStampFormatter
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
import com.aex.gekka.domain.util.rethrowIfCancellation
import com.aex.gekka.domain.util.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import timber.log.Timber
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Pure Clean Architecture ViewModel consuming ONLY `:domain` contracts and Use Cases.
 * - Combines preset catalog & DataStore settings atomically (no startup race or dropped custom presets).
 * - Re-probes Camera2 capabilities after runtime permission grant.
 * - Executes all video start/stop & LUT/disk operations off the Main Thread.
 */
@HiltViewModel
class CameraViewModel @Inject constructor(
    private val deviceIdentity: DeviceIdentity,
    private val cameraGateway: CameraGateway,
    private val mediaRepository: MediaRepository,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val toggleFavoritePreset: ToggleFavoritePresetUseCase,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val evaluateSmartHint: EvaluateSmartHintUseCase,
    private val applyPresetToCamera: ApplyPresetToCameraUseCase,
    private val developCapturedJpeg: DevelopCapturedJpegUseCase,
    private val backgroundDevelopQueue: BackgroundDevelopQueue,
    private val thermalStateSource: ThermalStateSource,
    private val audioFeedback: CameraAudioFeedback,
    private val startVideoRecording: StartVideoRecordingUseCase,
    private val stopVideoRecording: StopVideoRecordingUseCase,
    private val pauseVideoRecording: PauseVideoRecordingUseCase,
    private val resumeVideoRecording: ResumeVideoRecordingUseCase,
    private val saveVideoSnapshot: SaveVideoSnapshotUseCase,
    private val supportedVideoQualities: List<@JvmSuppressWildcards VideoQualityOption>,
    private val videoRecordingStateFlow: StateFlow<@JvmSuppressWildcards VideoRecordingState>,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    @param:ApplicationScope private val teardownScope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val elapsedClock: ElapsedClock
) : ViewModel() {

    private var signatureFrameConfig = SignatureFrameConfig(enabled = false)
    private var videoQualityOption = VideoQualityOption.UHD_4K_30
    private var lastBackLens: LensType = LensType.WIDE
    @Volatile
    private var deviceRotationDegrees: Int = 0
    @Volatile
    private var activeFullAspectRatio: Float? = null
    private var lastFlipTimestampMs: Long = 0L
    private var feedbackSeq: Long = 0L
    private var swipeBannerSeq: Long = 0L
    private var volumeShutterSeq: Long = 0L
    private var recordingTimerJob: Job? = null
    private var captureJob: Job? = null
    private var pausedFlipWatchdogJob: Job? = null
    private var lutLoadJob: Job? = null
    private var thumbnailLoadJob: Job? = null
    private var presetThumbJob: Job? = null
    private var latestRawSnapshot: Bitmap? = null
    @Volatile
    private var loadedLutPath: String? = null
    private val isStoppingVideo = AtomicBoolean(false)
    @Volatile
    private var pendingAtomicLutCommit: Boolean = false
    @Volatile
    private var isTogglingVideoPause: Boolean = false
    private var hasUserSelectedPreset: Boolean = false
    private var hasAppliedInitialPreset: Boolean = false
    @Volatile
    private var pendingPauseStop: Boolean = false
    @Volatile
    private var currentThermalLevel: ThermalLevel = ThermalLevel.NORMAL
    private var hasShownSevereThermalFeedback: Boolean = false

    private val _uiState = MutableStateFlow(
        CameraUiState(
            deviceIdentity = deviceIdentity,
            resolvedGrade = resolveShaderGrade(
                BuiltInPresets.DEFAULT,
                SimpleTweak.DEFAULT,
                BuiltInPresets.DEFAULT.defaultOpticalFx
            ),
            supportedVideoQualities = supportedVideoQualities.ifEmpty { listOf(VideoQualityOption.FHD_1080_30) }.toImmutableList(),
            videoQuality = resolveSupportedVideoQuality(VideoQualityOption.UHD_4K_30, supportedVideoQualities),
            showStandardModeBanner = deviceIdentity.isStandardFallback
        )
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val cameraSessionToken: Long = cameraGateway.acquireSessionToken()
    private var isSavingCustomPreset: Boolean = false

    init {
        probeHardwareCapabilities()
        observeCatalogAndSettings()
        observeCameraAndRecorderErrors()
        observeSceneHints()
        observeBackgroundDevelop()
        observeThermalPower()
        refreshLastPhotoThumbnail()
    }

    private fun observeCameraAndRecorderErrors() {
        viewModelScope.launch {
            cameraGateway.sessionState.collect { session ->
                if (session is CameraSessionState.Error && !pendingPauseStop) {
                    _uiState.update {
                        it.copy(
                            feedback = CameraFeedback.CameraUnavailable,
                            feedbackId = ++feedbackSeq
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            videoRecordingStateFlow.collect { recState ->
                when (recState) {
                    is VideoRecordingState.Recording -> {
                        if (!isTogglingVideoPause &&
                            (_uiState.value.isVideoPaused != recState.isPaused ||
                                _uiState.value.isRecordingVideoWithAudio != recState.hasAudioTrack)
                        ) {
                            _uiState.update {
                                it.copy(
                                    isVideoPaused = recState.isPaused,
                                    isRecordingVideoWithAudio = recState.hasAudioTrack
                                )
                            }
                        }
                    }
                    is VideoRecordingState.Interrupted -> {
                        if (_uiState.value.isRecordingVideo || _uiState.value.isTransitioningVideo) {
                            stopActiveRecordingAsync(interrupted = true)
                        }
                    }
                    is VideoRecordingState.Error -> {
                        if (_uiState.value.isRecordingVideo || _uiState.value.isTransitioningVideo) {
                            stopActiveRecordingAsync()
                        }
                    }
                    VideoRecordingState.Idle -> Unit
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
            forceAutoExtension = state.captureMode == CaptureMode.VIDEO
        )
        hasAppliedInitialPreset = true
        _uiState.update {
            it.copy(
                exposureOffset = applied.baselineEvSteps,
                baselineExposureOffset = applied.baselineEvSteps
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
                _uiState.update { it.copy(pendingDevelopCount = count) }
            }
        }
        viewModelScope.launch {
            backgroundDevelopQueue.results.collect { result ->
                _uiState.update {
                    it.copy(
                        lastSavedUri = result.savedUri ?: it.lastSavedUri,
                        feedback = if (result.succeeded) CameraFeedback.PhotoSaved else CameraFeedback.CaptureFailed,
                        feedbackId = ++feedbackSeq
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
                            feedback = CameraFeedback.ThermalThrottle,
                            feedbackId = ++feedbackSeq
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
            isIdle = false,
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
            state.copy(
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
                maxFocusDiopters = caps.maxFocusDiopters,
                availableSceneBoosts = availableBoosts.toImmutableList(),
                activeSceneBoost = resolvedBoost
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
                    val restoredFromSettings = if (!hasUserSelectedPreset) {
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
                    resolvedActive = nextActive
                    proToApply = if (settings.proModeEnabled) {
                        state.proOverrides.copy(enabled = true)
                    } else {
                        ProOverrides(enabled = false)
                    }

                    state.copy(
                        presets = presetList.toImmutableList(),
                        activePreset = nextActive,
                        activePresetTab = nextTab,
                        tweak = nextTweak,
                        opticalFx = nextOpticalFx,
                        resolvedGrade = if (!presetChanged && pendingAtomicLutCommit) {
                            state.resolvedGrade
                        } else {
                            resolveShaderGrade(nextActive, nextTweak, nextOpticalFx)
                        },
                        proModeEnabled = settings.proModeEnabled,
                        proOverrides = proToApply,
                        gridEnabled = settings.gridEnabled,
                        cameraSoundEnabled = settings.cameraSoundEnabled,
                        photoAspectRatio = settings.photoAspectRatio,
                        signatureFrame = settings.signatureFrame,
                        videoQuality = effectiveVideoQuality,
                        videoStabilizationEnabled = settings.videoStabilizationEnabled,
                        recordVideoAudio = settings.recordVideoAudio,
                        mirrorFrontCamera = settings.mirrorFrontCamera,
                        keepOriginalPhoto = settings.keepOriginalPhoto,
                        saveOrganicDng = settings.saveOrganicDng,
                        showStandardModeBanner = deviceIdentity.isStandardFallback &&
                            !settings.standardModeBannerDismissed,
                        showSwipeWhisper = !settings.hasSeenSwipeHint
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
                    _uiState.update {
                        it.copy(
                            availableSceneBoosts = availableBoosts.toImmutableList(),
                            activeSceneBoost = resolvedBoost
                        )
                    }
                    cameraGateway.setOrganicRawEnabled(resolvedBoost == PhotoSceneBoost.ORGANIC)
                }
                if ((presetChanged || !hasAppliedInitialPreset || boostChanged) &&
                    !_uiState.value.isRecordingVideo
                ) {
                    hasAppliedInitialPreset = true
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
                        state.copy(
                            activePresetTab = if (tabHasPreset) {
                                state.activePresetTab
                            } else {
                                PresetTab.tabForPreset(resolvedActive)
                            },
                            exposureOffset = applied.baselineEvSteps,
                            baselineExposureOffset = applied.baselineEvSteps
                        )
                    }
                }
                syncCameraTargetVideoFps()
                ensureLutHydrated(resolvedActive.lutAssetPath)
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
                    _uiState.update { it.copy(activeHint = hint) }
                }
            }
        }
    }

    fun selectPresetTab(tab: PresetTab) {
        _uiState.update { it.copy(activePresetTab = tab) }
        if (_uiState.value.isLookDrawerOpen) {
            generatePresetThumbnailsForActiveTab()
        }
    }

    fun onLookDrawerSnapshotCaptured(rawSnapshot: Bitmap?) {
        if (rawSnapshot == null || rawSnapshot.isRecycled) return
        presetThumbJob?.cancel()
        latestRawSnapshot = rawSnapshot
        if (_uiState.value.isLookDrawerOpen) {
            // Replace thumbnails in-place once rendered (never clear to emptyMap first -> 0 blink)
            generatePresetThumbnailsForActiveTab(forceRefreshAll = true)
        }
    }

    private fun generatePresetThumbnailsForActiveTab(forceRefreshAll: Boolean = false) {
        val seed = latestRawSnapshot?.takeIf { !it.isRecycled } ?: return
        val state = _uiState.value
        val activeTabPresets = state.activePresetTab.filterPresets(state.presets)
        val remainingPresets = state.presets.filter { p -> activeTabPresets.none { it.id == p.id } }

        val firstBatch = if (forceRefreshAll) {
            activeTabPresets
        } else {
            activeTabPresets.filter { it.id !in state.presetThumbnails }
        }
        val secondBatch = if (forceRefreshAll) {
            remainingPresets
        } else {
            remainingPresets.filter { it.id !in state.presetThumbnails }
        }
        if (firstBatch.isEmpty() && secondBatch.isEmpty()) return

        presetThumbJob?.cancel()
        presetThumbJob = viewModelScope.launch {
            if (firstBatch.isNotEmpty()) {
                val renderedFirst = runSuspendCatching {
                    galleryPreviewFacade.renderCameraPresetThumbnails(seed, firstBatch)
                }.getOrDefault(emptyMap())
                if (!isActive || latestRawSnapshot !== seed) return@launch
                if (renderedFirst.isNotEmpty()) {
                    _uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedFirst).toImmutableMap())
                    }
                }
            }
            // Quietly pre-warm remaining tabs so switching tabs never blinks from swatches to photos
            if (secondBatch.isNotEmpty()) {
                val renderedRest = runSuspendCatching {
                    galleryPreviewFacade.renderCameraPresetThumbnails(seed, secondBatch)
                }.getOrDefault(emptyMap())
                if (!isActive || latestRawSnapshot !== seed) return@launch
                if (renderedRest.isNotEmpty()) {
                    _uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedRest).toImmutableMap())
                    }
                }
            }
        }
    }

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
        _uiState.update {
            it.copy(
                activeSceneBoost = effective,
                exposureOffset = applied.baselineEvSteps,
                baselineExposureOffset = applied.baselineEvSteps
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
                availableSceneBoosts = available.toImmutableList(),
                activeSceneBoost = resolved,
                exposureOffset = applied?.baselineEvSteps ?: current.exposureOffset,
                baselineExposureOffset = applied?.baselineEvSteps ?: current.baselineExposureOffset,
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
        }
    }

    fun selectPreset(preset: CameraPreset, respectPreferredLens: Boolean = false) {
        val currentState = _uiState.value
        if (currentState.isCapturing) return

        hasUserSelectedPreset = true
        hasAppliedInitialPreset = true
        val prevLens = currentState.activeLens
        val nextTweak = SimpleTweak.DEFAULT
        val nextOpticalFx = preset.defaultOpticalFx.copy(dateStampEnabled = currentState.opticalFx.dateStampEnabled)
        val nextGrade = resolveShaderGrade(preset, nextTweak, nextOpticalFx)

        // During active video recording, keep live GPU color/LUT preset switching fluid while
        // locking Camera2 hardware recipe changes (FPS, Extension, Flash hints, lens switches).
        val lutAlreadyLoaded = preset.lutAssetPath == null ||
            (preset.lutAssetPath == loadedLutPath && currentState.activeLutData != null)

        if (currentState.isRecordingVideo) {
            _uiState.update { state ->
                val tabHasPreset = state.activePresetTab.filterPresets(state.presets)
                    .any { it.id == preset.id }
                state.copy(
                    activePreset = preset,
                    activePresetTab = if (tabHasPreset) state.activePresetTab else PresetTab.tabForPreset(preset),
                    tweak = nextTweak,
                    opticalFx = nextOpticalFx,
                    resolvedGrade = if (lutAlreadyLoaded) nextGrade else state.resolvedGrade,
                    activeLutData = if (preset.lutAssetPath == null) null else state.activeLutData,
                    activeHint = null
                )
            }
            pendingAtomicLutCommit = !lutAlreadyLoaded
            updateAppSettings { it.copy(lastSelectedPresetId = preset.id) }
            loadActiveLutAsync(preset.lutAssetPath, commitGradeOnReady = !lutAlreadyLoaded)
            return
        }

        val applied = applyPresetToCamera.applyWithResult(
            preset = preset,
            currentLens = prevLens,
            deviceIdentity = deviceIdentity,
            respectPreferredLens = respectPreferredLens,
            forceAutoExtension = currentState.captureMode == CaptureMode.VIDEO,
            extensionOverride = currentState.activeSceneBoost.extensionMode
        )
        val nextLens = applied.lens
        if (nextLens != LensType.FRONT) lastBackLens = nextLens

        _uiState.update { state ->
            val flashPrompt = if (nextLens != LensType.FRONT && state.captureMode == CaptureMode.PHOTO) {
                evaluateSmartHint.partyFlashPrompt(preset, state.flashMode)
            } else {
                null
            }
            val lensChanged = nextLens != prevLens
            val nextZoom = when {
                nextLens == LensType.FRONT -> 1.0f
                lensChanged -> nextLens.nominalZoom.coerceIn(state.minZoomRatio, state.maxZoomRatio)
                else -> state.currentZoomRatio
            }
            val tabHasPreset = state.activePresetTab.filterPresets(state.presets)
                .any { it.id == preset.id }
            state.copy(
                activePreset = preset,
                activePresetTab = if (tabHasPreset) state.activePresetTab else PresetTab.tabForPreset(preset),
                tweak = nextTweak,
                opticalFx = nextOpticalFx,
                resolvedGrade = if (lutAlreadyLoaded) nextGrade else state.resolvedGrade,
                activeLutData = if (preset.lutAssetPath == null) null else state.activeLutData,
                activeLens = nextLens,
                currentZoomRatio = nextZoom,
                exposureOffset = applied.baselineEvSteps,
                baselineExposureOffset = applied.baselineEvSteps,
                activeHint = flashPrompt
            )
        }
        pendingAtomicLutCommit = !lutAlreadyLoaded
        updateAppSettings { it.copy(lastSelectedPresetId = preset.id) }
        syncCameraTargetVideoFps()
        loadActiveLutAsync(preset.lutAssetPath, commitGradeOnReady = !lutAlreadyLoaded)
    }

    fun cycleGrainLevel() = updateOpticalFx { it.copy(grain = it.grain.next()) }

    fun toggleGlow() = updateOpticalFx { it.copy(glowEnabled = !it.glowEnabled) }

    private fun updateOpticalFx(transform: (OpticalFxState) -> OpticalFxState) {
        _uiState.update { state ->
            val updated = transform(state.opticalFx)
            state.copy(
                opticalFx = updated,
                resolvedGrade = resolveShaderGrade(state.activePreset, state.tweak, updated)
            )
        }
    }

    fun cyclePresetBySwipe(direction: Int) {
        val state = _uiState.value
        if (state.presets.size <= 1) return
        val currentIdx = state.presets.indexOfFirst { it.id == state.activePreset.id }.coerceAtLeast(0)
        val step = if (direction >= 0) 1 else -1
        val nextIdx = (currentIdx + step + state.presets.size) % state.presets.size
        val nextPreset = state.presets[nextIdx]
        if (state.showSwipeWhisper) {
            dismissSwipeWhisper()
        }
        selectPreset(nextPreset, respectPreferredLens = false)
        _uiState.update {
            it.copy(
                presetSwipeBannerName = nextPreset.name,
                presetSwipeBannerId = ++swipeBannerSeq
            )
        }
    }

    fun clearPresetSwipeBanner() = _uiState.update { it.copy(presetSwipeBannerName = null) }

    fun toggleFavorite(presetId: String) {
        viewModelScope.launch(ioDispatcher) { toggleFavoritePreset(presetId) }
    }

    fun selectLens(lens: LensType) {
        if (lens != LensType.FRONT) lastBackLens = lens
        val shouldClearVideoTorch = lens == LensType.FRONT &&
            _uiState.value.captureMode == CaptureMode.VIDEO &&
            _uiState.value.flashMode != FlashMode.OFF
        if (shouldClearVideoTorch) {
            cameraGateway.setFlashMode(FlashMode.OFF)
        }
        cameraGateway.setLens(lens)
        val snapZoom = if (lens == LensType.FRONT) 1.0f else lens.nominalZoom
        _uiState.update {
            it.copy(
                activeLens = lens,
                currentZoomRatio = snapZoom.coerceIn(it.minZoomRatio, it.maxZoomRatio),
                flashMode = if (shouldClearVideoTorch) FlashMode.OFF else it.flashMode,
                isAeAfLocked = false,
                activeHint = null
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
        val lensChanged = nearestLens != state.activeLens
        lastBackLens = nearestLens
        _uiState.update {
            it.copy(
                currentZoomRatio = nextZoom,
                activeLens = nearestLens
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
        _uiState.update { it.copy(exposureOffset = clamped) }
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
            _uiState.update { it.copy(isFlippingCameraWhilePaused = true, isAeAfLocked = false) }
            pausedFlipWatchdogJob?.cancel()
            pausedFlipWatchdogJob = viewModelScope.launch {
                delay(PAUSED_FLIP_SETTLE_TIMEOUT_MS)
                _uiState.update { it.copy(isFlippingCameraWhilePaused = false) }
            }
        }
        selectLens(if (state.activeLens == LensType.FRONT) lastBackLens else LensType.FRONT)
        return true
    }

    fun onCameraFlipSettled() {
        pausedFlipWatchdogJob?.cancel()
        pausedFlipWatchdogJob = null
        if (_uiState.value.isFlippingCameraWhilePaused) {
            _uiState.update { it.copy(isFlippingCameraWhilePaused = false) }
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
        _uiState.update {
            it.copy(
                captureMode = mode,
                flashMode = nextFlash,
                isAeAfLocked = false,
                isQuickTrayOpen = false,
                activeHint = null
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
                com.aex.gekka.domain.model.ExtensionMode.AUTO
            } else {
                current.activeSceneBoost.extensionMode
            }
        )
        _uiState.update {
            it.copy(
                exposureOffset = applied.baselineEvSteps,
                baselineExposureOffset = applied.baselineEvSteps
            )
        }
        syncSceneBoostAvailability(notifyOnReset = false)
        syncCameraTargetVideoFps()
    }

    fun toggleQuickTray() {
        if (_uiState.value.isRecordingVideo || _uiState.value.isCapturing) return
        _uiState.update {
            it.copy(
                isQuickTrayOpen = !it.isQuickTrayOpen,
                isLookDrawerOpen = false
            )
        }
    }

    fun closeQuickTray() = _uiState.update { it.copy(isQuickTrayOpen = false) }

    fun toggleLookDrawer() {
        val willOpen = !_uiState.value.isLookDrawerOpen
        if (!willOpen) {
            presetThumbJob?.cancel()
            latestRawSnapshot = null
        }
        _uiState.update {
            it.copy(
                isLookDrawerOpen = willOpen,
                isQuickTrayOpen = false
            )
        }
    }

    fun closeLookDrawer() {
        presetThumbJob?.cancel()
        latestRawSnapshot = null
        _uiState.update { it.copy(isLookDrawerOpen = false) }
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
        _uiState.update { state ->
            val clearedHint = if (mode != FlashMode.OFF && state.activeHint?.action == SmartHintAction.EnableFlash) {
                null
            } else {
                state.activeHint
            }
            state.copy(flashMode = mode, activeHint = clearedHint)
        }
        syncSceneBoostAvailability(notifyOnReset = mode != FlashMode.OFF)
    }

    fun toggleVideoTorch() {
        val state = _uiState.value
        if (state.captureMode != CaptureMode.VIDEO || state.activeLens == LensType.FRONT || !state.hasBackFlashUnit) return
        val next = if (state.flashMode == FlashMode.ON) FlashMode.OFF else FlashMode.ON
        cameraGateway.setFlashMode(next)
        _uiState.update { it.copy(flashMode = next) }
    }

    fun toggleDateStampQuick() {
        updateAppSettings { it.copy(dateStampEnabled = !it.dateStampEnabled) }
    }

    fun setTimerOption(option: TimerOption) {
        if (_uiState.value.isRecordingVideo || _uiState.value.isCapturing) return
        _uiState.update { it.copy(timerOption = option) }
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
        it.copy(isTweakSheetOpen = true, isQuickTrayOpen = false)
    }
    fun closeTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = false) }
    fun openSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = true) }
    fun closeSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = false) }
    fun openSettingsSheet() {
        if (_uiState.value.isRecordingVideo) return
        _uiState.update {
            it.copy(
                isSettingsSheetOpen = true,
                isQuickTrayOpen = false,
                isLookDrawerOpen = false
            )
        }
    }
    fun closeSettingsSheet() = _uiState.update { it.copy(isSettingsSheetOpen = false) }
    fun resetFineTweak() {
        _uiState.update { state ->
            val reset = state.tweak.copy(brightness = 0f, warmth = 0f, clarity = 0f)
            state.copy(
                tweak = reset,
                resolvedGrade = resolveShaderGrade(state.activePreset, reset, state.opticalFx)
            )
        }
    }

    fun resetTweak() {
        _uiState.update { state ->
            val defaultFx = state.activePreset.defaultOpticalFx.copy(
                dateStampEnabled = state.opticalFx.dateStampEnabled
            )
            state.copy(
                tweak = SimpleTweak.DEFAULT,
                opticalFx = defaultFx,
                resolvedGrade = resolveShaderGrade(state.activePreset, SimpleTweak.DEFAULT, defaultFx)
            )
        }
    }

    fun updateProOverrides(transform: (ProOverrides) -> ProOverrides) {
        var applied = ProOverrides()
        _uiState.update { state ->
            val updated = transform(state.proOverrides).copy(enabled = state.proModeEnabled)
            applied = updated
            state.copy(
                proOverrides = updated,
                isAeAfLocked = if (hasManualProOverrides(updated)) false else state.isAeAfLocked
            )
        }
        cameraGateway.setProOverrides(applied)
        syncSceneBoostAvailability(notifyOnReset = hasManualProOverrides(applied))
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        _uiState.update { state ->
            val updated = transform(state.tweak).clamped()
            state.copy(
                tweak = updated,
                resolvedGrade = resolveShaderGrade(state.activePreset, updated, state.opticalFx)
            )
        }
    }

    fun confirmSaveCustomPreset(name: String) {
        if (isSavingCustomPreset) return
        isSavingCustomPreset = true
        val state = _uiState.value
        viewModelScope.launch {
            try {
                val saved = withContext(ioDispatcher) {
                    saveCustomPreset(
                        name = name,
                        basePreset = state.activePreset,
                        tweak = state.tweak,
                        opticalFx = state.opticalFx
                    )
                }
                hasUserSelectedPreset = true
                _uiState.update { current ->
                    val updatedPresets = if (current.presets.any { p -> p.id == saved.id }) {
                        current.presets.map { p -> if (p.id == saved.id) saved else p }
                    } else {
                        current.presets + saved
                    }
                    current.copy(
                        presets = updatedPresets.toImmutableList(),
                        activePreset = saved,
                        activePresetTab = PresetTab.CUSTOM,
                        tweak = SimpleTweak.DEFAULT,
                        opticalFx = state.opticalFx,
                        resolvedGrade = resolveShaderGrade(saved, SimpleTweak.DEFAULT, state.opticalFx),
                        isSavePresetDialogOpen = false,
                        isTweakSheetOpen = false,
                        feedback = CameraFeedback.PresetSaved(saved.name),
                        feedbackId = ++feedbackSeq
                    )
                }
                if (_uiState.value.isLookDrawerOpen) {
                    generatePresetThumbnailsForActiveTab()
                }
                updateAppSettings { it.copy(lastSelectedPresetId = saved.id) }
            } finally {
                isSavingCustomPreset = false
            }
        }
    }

    fun applySmartHint() {
        val state = _uiState.value
        val hint = state.activeHint ?: return
        when (val action = hint.action) {
            SmartHintAction.EnableFlash -> {
                if (state.isRecordingVideo || state.activeLens == LensType.FRONT) {
                    _uiState.update { it.copy(activeHint = null) }
                    return
                }
                setFlashMode(FlashMode.ON)
            }
            is SmartHintAction.ApplyPreset -> {
                _uiState.value.presets.firstOrNull { it.id == action.presetId }?.let {
                    selectPreset(it, respectPreferredLens = true)
                }
            }
            is SmartHintAction.SwitchLens -> selectLens(action.lens)
            is SmartHintAction.SwitchLensAndPreset -> {
                selectLens(action.lens)
                _uiState.value.presets.firstOrNull { it.id == action.presetId }?.let {
                    selectPreset(it, respectPreferredLens = false)
                }
            }
            is SmartHintAction.EnableSceneBoost -> {
                setSceneBoost(action.boost)
            }
            SmartHintAction.Acknowledge -> {
                evaluateSmartHint.dismiss(hint.id, elapsedClock.elapsedRealtimeMs())
            }
        }
        _uiState.update { it.copy(activeHint = null) }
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
        _uiState.update { it.copy(activeHint = null) }
    }

    fun dismissStandardModeBanner() {
        updateAppSettings { it.copy(standardModeBannerDismissed = true) }
        _uiState.update { it.copy(showStandardModeBanner = false) }
    }

    fun dismissSwipeWhisper() {
        if (!_uiState.value.showSwipeWhisper) return
        updateAppSettings { it.copy(hasSeenSwipeHint = true) }
        _uiState.update { it.copy(showSwipeWhisper = false) }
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
                    isAeAfLocked = false,
                    exposureOffset = it.baselineExposureOffset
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
        _uiState.update { it.copy(isAeAfLocked = true) }
        return true
    }

    fun unlockAeAf() {
        if (!_uiState.value.isAeAfLocked) return
        cameraGateway.unlockAeAf()
        _uiState.update { it.copy(isAeAfLocked = false) }
    }

    fun setAeLockSuspendedForEvDrag(suspended: Boolean) {
        if (_uiState.value.isAeAfLocked) {
            cameraGateway.setAeLockSuspendedForEvDrag(suspended)
        }
    }

    fun cancelCountdown(): Boolean {
        if (_uiState.value.countdownSeconds <= 0) return false
        captureJob?.cancel()
        captureJob = null
        _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
        return true
    }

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

    fun onPhotoShutterClicked() {
        val state = _uiState.value
        if (state.isRecordingVideo) return
        // Allow tapping shutter during countdown to cancel an accidental 3s/10s timer
        if (state.countdownSeconds > 0) {
            captureJob?.cancel()
            captureJob = null
            _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
            return
        }
        if (state.isCapturing) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_PHOTO_STORAGE_BYTES)) {
            _uiState.update {
                it.copy(
                    feedback = CameraFeedback.LowStorage,
                    feedbackId = ++feedbackSeq
                )
            }
            return
        }
        if (state.pendingDevelopCount >= BackgroundDevelopQueue.DEFAULT_MAX_PENDING_JOBS) {
            _uiState.update {
                it.copy(
                    feedback = CameraFeedback.DevelopQueueFull,
                    feedbackId = ++feedbackSeq
                )
            }
            return
        }

        _uiState.update { it.copy(isCapturing = true) }
        captureJob = viewModelScope.launch {
            try {
                for (remaining in state.timerOption.seconds downTo 1) {
                    _uiState.update { it.copy(countdownSeconds = remaining) }
                    delay(1_000L)
                }
                _uiState.update { it.copy(countdownSeconds = 0) }

                val current = _uiState.value
                val frameSnapshot = signatureFrameConfig
                val dateStampText = if (current.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format()
                } else {
                    null
                }
                val triggerSelfieFlash = PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                    activeLens = current.activeLens,
                    captureMode = current.captureMode,
                    flashMode = current.flashMode,
                    metrics = cameraGateway.sceneMetrics.value
                )
                if (triggerSelfieFlash) {
                    _uiState.update { it.copy(isSelfieScreenFlashActive = true) }
                    delay(SELFIE_FLASH_PRE_CAPTURE_MS)
                }
                if (current.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                    audioFeedback.playShutterClick()
                }
                val useOrganicRaw = OrganicRawPolicy.shouldUseOrganicRaw(
                    boost = current.activeSceneBoost,
                    activeLens = current.activeLens,
                    flashMode = current.flashMode,
                    currentZoomRatio = current.currentZoomRatio,
                    thermalLevel = currentThermalLevel,
                    supportsRawSensor = cameraGateway.capabilities.value.supportsRawSensor
                )
                val organicResult = if (useOrganicRaw) {
                    val frameCount = OrganicRawPolicy.resolveBurstFrameCount(
                        iso = cameraGateway.sceneMetrics.value.iso,
                        thermalLevel = currentThermalLevel
                    )
                    if (frameCount > 1) {
                        _uiState.update { it.copy(organicBurstProgress = 0.08f) }
                    }
                    cameraGateway.captureOrganicPhoto(
                        frameCount = frameCount,
                        includeDng = current.saveOrganicDng,
                        onBurstProgress = { progress ->
                            if (frameCount > 1) {
                                _uiState.update { it.copy(organicBurstProgress = progress.coerceIn(0.08f, 1f)) }
                            }
                        }
                    ).also {
                        _uiState.update { it.copy(organicBurstProgress = null) }
                    }
                } else {
                    null
                }
                val dngBytes = organicResult?.dngBytes
                if (dngBytes != null) {
                    val dngPresetName = current.activePreset.name
                    viewModelScope.launch(ioDispatcher) {
                        mediaRepository.saveOrganicDngBytes(dngBytes, dngPresetName)
                    }
                }
                val rawJpeg = organicResult?.jpegBytes ?: cameraGateway.captureJpegBytes()
                if (triggerSelfieFlash) {
                    _uiState.update { it.copy(isSelfieScreenFlashActive = false) }
                }
                if (rawJpeg == null) {
                    if (!pendingPauseStop) {
                        _uiState.update {
                            it.copy(
                                feedback = CameraFeedback.CaptureFailed,
                                feedbackId = ++feedbackSeq
                            )
                        }
                    }
                } else {
                    val fullAspectSnapshot = activeFullAspectRatio
                    val shouldMirror = current.activeLens == LensType.FRONT && current.mirrorFrontCamera
                    val shouldSaveOriginal = current.keepOriginalPhoto
                    val enqueued = backgroundDevelopQueue.tryEnqueue {
                        developCapturedJpeg(
                            rawJpegBytes = rawJpeg,
                            preset = current.activePreset,
                            tweak = current.tweak,
                            frameConfig = frameSnapshot,
                            deviceMarketingName = deviceIdentity.marketingName,
                            aspectRatio = current.photoAspectRatio,
                            opticalFx = current.opticalFx,
                            dateStampText = dateStampText,
                            fullAspectOverride = fullAspectSnapshot,
                            mirrorHorizontal = shouldMirror,
                            saveOriginalCopy = shouldSaveOriginal
                        )
                    }
                    if (!enqueued) {
                        _uiState.update {
                            it.copy(
                                feedback = CameraFeedback.DevelopQueueFull,
                                feedbackId = ++feedbackSeq
                            )
                        }
                    }
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        countdownSeconds = 0,
                        organicBurstProgress = null,
                        isSelfieScreenFlashActive = false
                    )
                }
            }
        }
    }

    fun setRecordVideoAudio(enabled: Boolean) {
        if (_uiState.value.recordVideoAudio == enabled) return
        _uiState.update { it.copy(recordVideoAudio = enabled) }
        updateAppSettings { it.copy(recordVideoAudio = enabled) }
    }

    fun toggleVideoAudio() {
        setRecordVideoAudio(!_uiState.value.recordVideoAudio)
    }

    fun showFeedback(feedback: CameraFeedback) {
        _uiState.update { it.copy(feedback = feedback, feedbackId = ++feedbackSeq) }
    }

    fun togglePauseVideoRecording() {
        val state = _uiState.value
        if (!state.isRecordingVideo || state.isTransitioningVideo || isTogglingVideoPause) return
        val wantPause = !state.isVideoPaused
        if (!wantPause && state.isFlippingCameraWhilePaused) return
        isTogglingVideoPause = true
        viewModelScope.launch {
            var ok = false
            try {
                ok = withContext(ioDispatcher) {
                    if (wantPause) {
                        pauseVideoRecording()
                    } else {
                        resumeVideoRecording()
                    }
                }
            } finally {
                isTogglingVideoPause = false
            }
            if (ok && _uiState.value.isRecordingVideo) {
                _uiState.update { it.copy(isVideoPaused = wantPause) }
            } else if (!ok && _uiState.value.isRecordingVideo) {
                _uiState.update {
                    it.copy(
                        feedback = CameraFeedback.VideoPauseFailed,
                        feedbackId = ++feedbackSeq
                    )
                }
            }
        }
    }

    fun onVideoSnapshotCaptured(rawBitmap: Bitmap?) {
        if (rawBitmap == null || rawBitmap.isRecycled) {
            _uiState.update {
                it.copy(
                    isTakingVideoSnapshot = false,
                    feedback = CameraFeedback.CaptureFailed,
                    feedbackId = ++feedbackSeq
                )
            }
            return
        }
        val state = _uiState.value
        if (!mediaRepository.hasEnoughStorageBytes(MIN_PHOTO_STORAGE_BYTES)) {
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
            _uiState.update {
                it.copy(
                    isTakingVideoSnapshot = false,
                    feedback = CameraFeedback.LowStorage,
                    feedbackId = ++feedbackSeq
                )
            }
            return
        }
        val presetName = state.activePreset.name
        val rotationDeg = deviceRotationDegrees
        val shouldUnmirrorFront = state.activeLens == LensType.FRONT && !state.mirrorFrontCamera
        viewModelScope.launch {
            val savedUri = withContext(ioDispatcher) {
                var oriented: Bitmap = rawBitmap
                try {
                    val rot = ((rotationDeg % 360) + 360) % 360
                    if (rot != 0 || shouldUnmirrorFront) {
                        val matrix = Matrix().apply {
                            if (rot != 0) {
                                postRotate(rot.toFloat())
                            }
                            if (shouldUnmirrorFront) {
                                val rotW = if (rot == 90 || rot == 270) rawBitmap.height else rawBitmap.width
                                val rotH = if (rot == 90 || rot == 270) rawBitmap.width else rawBitmap.height
                                postScale(-1f, 1f, rotW * 0.5f, rotH * 0.5f)
                            }
                        }
                        oriented = Bitmap.createBitmap(
                            rawBitmap,
                            0,
                            0,
                            rawBitmap.width,
                            rawBitmap.height,
                            matrix,
                            true
                        )
                    }
                    val stream = ByteArrayOutputStream()
                    val ok = oriented.compress(Bitmap.CompressFormat.JPEG, 95, stream)
                    if (!ok) return@withContext null
                    saveVideoSnapshot(stream.toByteArray(), presetName)
                } catch (e: Throwable) {
                    e.rethrowIfCancellation()
                    Timber.w(e, "Failed to capture video snapshot")
                    null
                } finally {
                    if (oriented !== rawBitmap && !oriented.isRecycled) {
                        oriented.recycle()
                    }
                    if (!rawBitmap.isRecycled) {
                        rawBitmap.recycle()
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isTakingVideoSnapshot = false,
                    lastSavedUri = savedUri ?: it.lastSavedUri,
                    feedback = if (savedUri != null) CameraFeedback.SnapshotSaved else CameraFeedback.CaptureFailed,
                    feedbackId = ++feedbackSeq
                )
            }
            savedUri?.let { uri -> refreshLastPhotoThumbnail(uri) }
        }
    }

    fun markTakingVideoSnapshot(): Boolean {
        val state = _uiState.value
        if (!state.isRecordingVideo || state.isTransitioningVideo || state.isTakingVideoSnapshot) return false
        _uiState.update { it.copy(isTakingVideoSnapshot = true) }
        return true
    }

    fun toggleVideoRecording(hasAudioPermission: Boolean) {
        val state = _uiState.value
        if (state.countdownSeconds > 0) {
            cancelCountdown()
            return
        }
        if (state.isTransitioningVideo || state.isCapturing) return
        if (state.isRecordingVideo) {
            stopActiveRecordingAsync()
        } else {
            if (!mediaRepository.hasEnoughStorageBytes(MIN_VIDEO_STORAGE_BYTES)) {
                _uiState.update {
                    it.copy(
                        feedback = CameraFeedback.LowStorage,
                        feedbackId = ++feedbackSeq
                    )
                }
                return
            }
            pendingPauseStop = false
            val timerSeconds = state.timerOption.seconds
            if (timerSeconds > 0) {
                captureJob?.cancel()
                captureJob = viewModelScope.launch {
                    _uiState.update { it.copy(isCapturing = true) }
                    var finishedCountdown = false
                    try {
                        for (remaining in timerSeconds downTo 1) {
                            _uiState.update { it.copy(countdownSeconds = remaining) }
                            delay(1_000L)
                        }
                        finishedCountdown = !pendingPauseStop
                    } finally {
                        _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
                    }
                    if (finishedCountdown) {
                        startActiveRecordingAsync(hasAudioPermission)
                    }
                }
            } else {
                startActiveRecordingAsync(hasAudioPermission)
            }
        }
    }

    fun onHostPaused() {
        pendingPauseStop = true
        thermalStateSource.stop()
        presetThumbJob?.cancel()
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
                    isSelfieScreenFlashActive = false,
                    isTakingVideoSnapshot = false,
                    isAeAfLocked = false,
                    isFlippingCameraWhilePaused = false
                )
            }
        }
        if (_uiState.value.captureMode == CaptureMode.VIDEO && _uiState.value.flashMode == FlashMode.ON) {
            cameraGateway.setFlashMode(FlashMode.OFF)
            _uiState.update { it.copy(flashMode = FlashMode.OFF) }
        }
        // Cancel any pending photo countdown timer so it never fires against a detached camera
        if (_uiState.value.countdownSeconds > 0) {
            captureJob?.cancel()
            captureJob = null
            _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
        }
        if (_uiState.value.isRecordingVideo && !_uiState.value.isTransitioningVideo) {
            stopActiveRecordingAsync(useTeardownScope = true)
        }
    }

    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    fun peekCachedThumbnail(uri: MediaUri): Bitmap? {
        val state = _uiState.value
        return if (state.lastSavedUri == uri) state.lastPhotoThumbnail else null
    }

    override fun onCleared() {
        recordingTimerJob?.cancel()
        captureJob?.cancel()
        val wasRecording = _uiState.value.isRecordingVideo && isStoppingVideo.compareAndSet(false, true)
        val token = cameraSessionToken
        // Perform blocking teardown off the Main Thread on application-scoped IO dispatcher;
        // releaseSession(token) no-ops if a newly relaunched MainActivity already owns CameraEngine.
        teardownScope.launch {
            if (wasRecording) {
                try {
                    stopVideoRecording()
                } finally {
                    isStoppingVideo.set(false)
                }
            }
            audioFeedback.release()
            cameraGateway.releaseSession(token)
        }
    }

    private fun startActiveRecordingAsync(hasAudioPermission: Boolean) {
        if (_uiState.value.isTransitioningVideo) return
        _uiState.update { it.copy(isTransitioningVideo = true) }
        viewModelScope.launch {
            try {
                val preset = _uiState.value.activePreset
                val targetFps = videoQualityOption.fps
                val userWantsAudio = _uiState.value.recordVideoAudio
                val requestedAudio = hasAudioPermission && userWantsAudio
                cameraGateway.setTargetVideoFps(targetFps)
                val startedUri = withContext(ioDispatcher) {
                    startVideoRecording(
                        presetName = preset.name,
                        quality = videoQualityOption,
                        preferredPresetFps = null,
                        withAudio = requestedAudio,
                        rotationDegrees = deviceRotationDegrees
                    )
                }
                if (startedUri == null) {
                    _uiState.update {
                        it.copy(
                            feedback = CameraFeedback.VideoFailed,
                            feedbackId = ++feedbackSeq
                        )
                    }
                    return@launch
                }
                // If host paused while MediaRecorder was preparing, abort immediately to prevent background leak
                if (pendingPauseStop) {
                    withContext(ioDispatcher + NonCancellable) { stopVideoRecording() }
                    return@launch
                }
                val recorderAudioState = (videoRecordingStateFlow.value as? VideoRecordingState.Recording)?.hasAudioTrack
                val actualHasAudio = if (recorderAudioState != null) {
                    requestedAudio && recorderAudioState
                } else {
                    requestedAudio
                }
                val fellBackToSilent = userWantsAudio && !actualHasAudio
                _uiState.update {
                    it.copy(
                        isRecordingVideo = true,
                        isRecordingVideoWithAudio = actualHasAudio,
                        isVideoPaused = false,
                        isTransitioningVideo = false,
                        recordingSeconds = 0,
                        activeHint = null,
                        isQuickTrayOpen = false,
                        feedback = if (fellBackToSilent) CameraFeedback.VideoMutedNoMic else it.feedback,
                        feedbackId = if (fellBackToSilent) ++feedbackSeq else it.feedbackId
                    )
                }
                if (_uiState.value.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                    audioFeedback.playVideoStart()
                }
                recomputePowerPolicy()
                recordingTimerJob?.cancel()
                recordingTimerJob = viewModelScope.launch {
                    var activeElapsedMs = 0L
                    var lastTickMs = elapsedClock.elapsedRealtimeMs()
                    while (isActive) {
                        delay(RECORDING_TIMER_TICK_MS)
                        val now = elapsedClock.elapsedRealtimeMs()
                        val deltaMs = (now - lastTickMs).coerceAtLeast(0L)
                        lastTickMs = now
                        if (!_uiState.value.isVideoPaused) {
                            activeElapsedMs += deltaMs
                            val nextSec = (activeElapsedMs / 1_000L).toInt()
                            if (nextSec != _uiState.value.recordingSeconds) {
                                _uiState.update { it.copy(recordingSeconds = nextSec) }
                            }
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(isTransitioningVideo = false) }
            }
        }
    }

    private fun stopActiveRecordingAsync(
        useTeardownScope: Boolean = false,
        interrupted: Boolean = false
    ) {
        if (!isStoppingVideo.compareAndSet(false, true)) return
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _uiState.update { it.copy(isTransitioningVideo = true) }
        val targetScope = if (useTeardownScope) teardownScope else viewModelScope
        targetScope.launch {
            try {
                val savedUri = withContext(ioDispatcher + NonCancellable) { stopVideoRecording() }
                if (_uiState.value.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                    audioFeedback.playVideoStop()
                }
                _uiState.update {
                    it.copy(
                        isRecordingVideo = false,
                        isRecordingVideoWithAudio = true,
                        isVideoPaused = false,
                        isFlippingCameraWhilePaused = false,
                        isTakingVideoSnapshot = false,
                        recordingSeconds = 0,
                        lastSavedUri = savedUri ?: it.lastSavedUri,
                        feedback = when {
                            savedUri != null && interrupted -> CameraFeedback.VideoInterruptedSaved
                            savedUri != null -> CameraFeedback.VideoSaved
                            else -> CameraFeedback.VideoFailed
                        },
                        feedbackId = ++feedbackSeq
                    )
                }
                savedUri?.let { uri ->
                    viewModelScope.launch { refreshLastPhotoThumbnail(uri) }
                }
                recomputePowerPolicy()
                syncCameraTargetVideoFps()
            } finally {
                isStoppingVideo.set(false)
                _uiState.update { it.copy(isTransitioningVideo = false) }
            }
        }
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

    private fun ensureLutHydrated(lutPath: String?) {
        if (lutPath != loadedLutPath || (lutPath != null && _uiState.value.activeLutData == null)) {
            loadActiveLutAsync(lutPath)
        }
    }

    private fun loadActiveLutAsync(
        lutPath: String?,
        commitGradeOnReady: Boolean = false
    ) {
        loadedLutPath = lutPath
        lutLoadJob?.cancel()
        if (lutPath == null) {
            pendingAtomicLutCommit = false
            _uiState.update { state ->
                state.copy(
                    activeLutData = null,
                    resolvedGrade = if (commitGradeOnReady) {
                        resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
                    } else {
                        state.resolvedGrade
                    }
                )
            }
            return
        }
        pendingAtomicLutCommit = commitGradeOnReady
        lutLoadJob = viewModelScope.launch(ioDispatcher) {
            val loaded = galleryPreviewFacade.loadLut(lutPath)
            if (isActive && loadedLutPath == lutPath) {
                pendingAtomicLutCommit = false
                _uiState.update { state ->
                    // Commit LUT & grade atomically in 1 state emission so GPU never blinks `newGrade + oldLut`
                    state.copy(
                        activeLutData = loaded,
                        resolvedGrade = if (commitGradeOnReady) {
                            resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
                        } else {
                            state.resolvedGrade
                        }
                    )
                }
            }
        }
    }

    private fun refreshLastPhotoThumbnail(explicitUri: MediaUri? = null) {
        thumbnailLoadJob?.cancel()
        thumbnailLoadJob = viewModelScope.launch {
            val targetUri = explicitUri ?: runSuspendCatching {
                listGalleryPhotos(limit = 1).firstOrNull()?.uri
            }.getOrNull()
            if (targetUri == null) {
                if (explicitUri == null) {
                    _uiState.update { it.copy(lastSavedUri = null, lastPhotoThumbnail = null) }
                }
                return@launch
            }
            val thumb = runCatching { galleryPreviewFacade.loadThumbnail(targetUri) }.getOrNull()
            if (!isActive) return@launch
            _uiState.update {
                it.copy(
                    lastSavedUri = targetUri,
                    lastPhotoThumbnail = thumb ?: it.lastPhotoThumbnail
                )
            }
        }
    }

    internal companion object {
        private const val FLIP_COOLDOWN_MS = 450L
        private const val PAUSED_FLIP_SETTLE_TIMEOUT_MS = 1_500L
        private const val SELFIE_FLASH_PRE_CAPTURE_MS = 140L
        private const val RECORDING_TIMER_TICK_MS = 200L
        private const val MIN_PHOTO_STORAGE_BYTES = 25L * 1024L * 1024L
        private const val MIN_VIDEO_STORAGE_BYTES = 100L * 1024L * 1024L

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
