package com.aex.noctis.ui.camera

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.ProOverrides
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.model.SmartHintAction
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.repository.CameraGateway
import com.aex.noctis.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.noctis.domain.usecase.CaptureGradedPhotoUseCase
import com.aex.noctis.domain.usecase.EvaluateSmartHintUseCase
import com.aex.noctis.domain.usecase.ListGalleryPhotosUseCase
import com.aex.noctis.domain.usecase.ObserveAppSettingsUseCase
import com.aex.noctis.domain.usecase.ObservePresetsUseCase
import com.aex.noctis.domain.usecase.ResolveShaderGradeUseCase
import com.aex.noctis.domain.usecase.SaveCustomPresetUseCase
import com.aex.noctis.domain.usecase.StartVideoRecordingUseCase
import com.aex.noctis.domain.usecase.StopVideoRecordingUseCase
import com.aex.noctis.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.noctis.domain.usecase.UpdateAppSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pure Clean Architecture ViewModel consuming ONLY `:domain` contracts and Use Cases.
 */
class CameraViewModel(
    private val deviceIdentity: DeviceIdentity,
    private val cameraGateway: CameraGateway,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val toggleFavoritePreset: ToggleFavoritePresetUseCase,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val evaluateSmartHint: EvaluateSmartHintUseCase,
    private val applyPresetToCamera: ApplyPresetToCameraUseCase,
    private val captureGradedPhoto: CaptureGradedPhotoUseCase,
    private val startVideoRecording: StartVideoRecordingUseCase,
    private val stopVideoRecording: StopVideoRecordingUseCase,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val loadLut: (String) -> CubeLutData?,
    private val loadThumbnail: suspend (MediaUri) -> Bitmap?
) : ViewModel() {

    private var signatureFrameConfig = SignatureFrameConfig(enabled = false)
    private var videoQualityOption = VideoQualityOption.UHD_4K_30
    private var lastBackLens: LensType = LensType.WIDE
    private var recordingTimerJob: Job? = null
    private var lutLoadJob: Job? = null
    private var loadedLutPath: String? = null

    private val _uiState = MutableStateFlow(
        CameraUiState(
            deviceIdentity = deviceIdentity,
            resolvedGrade = resolveShaderGrade(BuiltInPresets.LEICA_NATURAL, SimpleTweak.DEFAULT),
            showStandardModeBanner = deviceIdentity.isStandardFallback
        )
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    init {
        val caps = cameraGateway.probeCapabilities(deviceIdentity)
        _uiState.update { state ->
            state.copy(
                availableBackLenses = caps.availableBackLenses,
                hasFrontCamera = caps.hasFrontCamera,
                isoRange = caps.isoRange,
                shutterRangeNanos = caps.shutterRangeNanos,
                maxFocusDiopters = caps.maxFocusDiopters
            )
        }
        observeCatalogAndSettings()
        observeSceneHints()
        refreshLastPhotoThumbnail()
    }

    private fun observeCatalogAndSettings() {
        viewModelScope.launch {
            observePresets().collect { presetList ->
                val activeId = _uiState.value.activePreset.id
                val updatedActive = presetList.firstOrNull { it.id == activeId }
                    ?: presetList.firstOrNull()
                    ?: BuiltInPresets.LEICA_NATURAL
                _uiState.update { state ->
                    state.copy(
                        presets = presetList,
                        activePreset = updatedActive,
                        resolvedGrade = resolveShaderGrade(updatedActive, state.tweak)
                    )
                }
                ensureLutHydrated(updatedActive.lutAssetPath)
            }
        }

        viewModelScope.launch {
            observeAppSettings().collect { settings ->
                signatureFrameConfig = settings.signatureFrame
                videoQualityOption = settings.videoQuality
                val desiredPreset = _uiState.value.presets.firstOrNull { it.id == settings.lastSelectedPresetId }
                val updatedPro = if (settings.proModeEnabled) {
                    _uiState.value.proOverrides.copy(enabled = true)
                } else {
                    ProOverrides(enabled = false)
                }
                cameraGateway.setProOverrides(updatedPro)
                var hydratedLutPath: String? = null
                _uiState.update { state ->
                    val nextActive = desiredPreset ?: state.activePreset
                    hydratedLutPath = nextActive.lutAssetPath
                    state.copy(
                        activePreset = nextActive,
                        resolvedGrade = resolveShaderGrade(nextActive, state.tweak),
                        proModeEnabled = settings.proModeEnabled,
                        proOverrides = updatedPro,
                        showStandardModeBanner = deviceIdentity.isStandardFallback &&
                            !settings.standardModeBannerDismissed
                    )
                }
                ensureLutHydrated(hydratedLutPath)
            }
        }
    }

    private fun observeSceneHints() {
        viewModelScope.launch {
            cameraGateway.sceneMetrics.collect { metrics ->
                val state = _uiState.value
                if (state.isCapturing || state.isRecordingVideo || state.activeLens == LensType.FRONT) {
                    return@collect
                }
                val hint = evaluateSmartHint(
                    metrics = metrics,
                    activePreset = state.activePreset,
                    availableLenses = cameraGateway.capabilities.value.allAvailableLenses,
                    nowMs = System.currentTimeMillis()
                )
                if (hint != null) {
                    _uiState.update { it.copy(activeHint = hint) }
                }
            }
        }
    }

    fun selectPreset(preset: CameraPreset, respectPreferredLens: Boolean = false) {
        val nextTweak = SimpleTweak.DEFAULT
        val nextGrade = resolveShaderGrade(preset, nextTweak)
        val nextLens = applyPresetToCamera(
            preset = preset,
            currentLens = _uiState.value.activeLens,
            deviceIdentity = deviceIdentity,
            respectPreferredLens = respectPreferredLens && !_uiState.value.isRecordingVideo
        )
        if (nextLens != LensType.FRONT) lastBackLens = nextLens

        _uiState.update { state ->
            state.copy(
                activePreset = preset,
                tweak = nextTweak,
                resolvedGrade = nextGrade,
                activeLens = nextLens,
                activeHint = null
            )
        }
        updateAppSettings { it.copy(lastSelectedPresetId = preset.id) }
        loadActiveLutAsync(preset.lutAssetPath)
    }

    fun toggleFavorite(presetId: String) = toggleFavoritePreset(presetId)

    fun selectLens(lens: LensType) {
        if (lens != LensType.FRONT) lastBackLens = lens
        cameraGateway.setLens(lens)
        _uiState.update { it.copy(activeLens = lens, activeHint = null) }
    }

    fun flipCamera() {
        val state = _uiState.value
        if (!state.hasFrontCamera || state.isRecordingVideo) return
        selectLens(if (state.activeLens == LensType.FRONT) lastBackLens else LensType.FRONT)
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecordingVideo) return
        _uiState.update { it.copy(captureMode = mode) }
    }

    fun cycleFlashMode() {
        val next = when (_uiState.value.flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.OFF
        }
        cameraGateway.setFlashMode(next)
        _uiState.update { it.copy(flashMode = next) }
    }

    fun cycleTimer() {
        val next = when (_uiState.value.timerOption) {
            TimerOption.OFF -> TimerOption.THREE_SEC
            TimerOption.THREE_SEC -> TimerOption.TEN_SEC
            TimerOption.TEN_SEC -> TimerOption.OFF
        }
        _uiState.update { it.copy(timerOption = next) }
    }

    fun openTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = true) }
    fun closeTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = false) }
    fun openSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = true) }
    fun closeSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = false) }
    fun openSettingsSheet() = _uiState.update { it.copy(isSettingsSheetOpen = true) }
    fun closeSettingsSheet() = _uiState.update { it.copy(isSettingsSheetOpen = false) }
    fun resetTweak() = updateTweak { SimpleTweak.DEFAULT }

    fun updateProOverrides(transform: (ProOverrides) -> ProOverrides) {
        _uiState.update { state ->
            val updated = transform(state.proOverrides).copy(enabled = state.proModeEnabled)
            cameraGateway.setProOverrides(updated)
            state.copy(proOverrides = updated)
        }
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        _uiState.update { state ->
            val updated = transform(state.tweak).clamped()
            state.copy(
                tweak = updated,
                resolvedGrade = resolveShaderGrade(state.activePreset, updated)
            )
        }
    }

    fun confirmSaveCustomPreset(name: String) {
        val state = _uiState.value
        val saved = saveCustomPreset(name = name, basePreset = state.activePreset, tweak = state.tweak)
        _uiState.update {
            it.copy(
                activePreset = saved,
                tweak = SimpleTweak.DEFAULT,
                resolvedGrade = resolveShaderGrade(saved, SimpleTweak.DEFAULT),
                isSavePresetDialogOpen = false,
                isTweakSheetOpen = false,
                feedback = CameraFeedback.PresetSaved(saved.name)
            )
        }
        updateAppSettings { it.copy(lastSelectedPresetId = saved.id) }
    }

    fun applySmartHint() {
        val hint = _uiState.value.activeHint ?: return
        when (val action = hint.action) {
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
        }
        _uiState.update { it.copy(activeHint = null) }
    }

    fun dismissSmartHint() {
        val hint = _uiState.value.activeHint ?: return
        evaluateSmartHint.dismiss(hint.id, System.currentTimeMillis())
        _uiState.update { it.copy(activeHint = null) }
    }

    fun dismissStandardModeBanner() {
        updateAppSettings { it.copy(standardModeBannerDismissed = true) }
        _uiState.update { it.copy(showStandardModeBanner = false) }
    }

    fun onTapToFocus(normalizedX: Float, normalizedY: Float) =
        cameraGateway.triggerTapToFocus(normalizedX, normalizedY)

    fun onDeviceRotationChanged(degrees: Int) =
        cameraGateway.setDeviceRotationDegrees(degrees)

    fun onPhotoShutterClicked() {
        val state = _uiState.value
        if (state.isCapturing || state.isRecordingVideo) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true) }
            try {
                for (remaining in state.timerOption.seconds downTo 1) {
                    _uiState.update { it.copy(countdownSeconds = remaining) }
                    delay(1_000L)
                }
                _uiState.update { it.copy(countdownSeconds = 0) }

                val savedUri = captureGradedPhoto(
                    preset = _uiState.value.activePreset,
                    tweak = _uiState.value.tweak,
                    frameConfig = signatureFrameConfig,
                    deviceMarketingName = deviceIdentity.marketingName
                )
                _uiState.update {
                    it.copy(
                        lastSavedUri = savedUri ?: it.lastSavedUri,
                        feedback = if (savedUri != null) CameraFeedback.PhotoSaved else CameraFeedback.CaptureFailed
                    )
                }
                if (savedUri != null) {
                    refreshLastPhotoThumbnail(savedUri)
                }
            } finally {
                _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
            }
        }
    }

    fun toggleVideoRecording(hasAudioPermission: Boolean) {
        val state = _uiState.value
        if (state.isTransitioningVideo || state.isCapturing) return
        if (state.isRecordingVideo) {
            stopActiveRecordingAsync()
        } else {
            startActiveRecordingAsync(hasAudioPermission)
        }
    }

    fun onHostPaused() {
        if (_uiState.value.isRecordingVideo && !_uiState.value.isTransitioningVideo) {
            stopActiveRecordingAsync()
        }
    }

    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    override fun onCleared() {
        recordingTimerJob?.cancel()
        if (_uiState.value.isRecordingVideo) {
            stopVideoRecording()
        }
        cameraGateway.release()
    }

    private fun startActiveRecordingAsync(hasAudioPermission: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTransitioningVideo = true) }
            try {
                val preset = _uiState.value.activePreset
                val startedUri = withContext(Dispatchers.IO) {
                    startVideoRecording(
                        presetName = preset.name,
                        quality = videoQualityOption,
                        preferredPresetFps = preset.hardware.preferredVideoFps,
                        withAudio = hasAudioPermission
                    )
                }
                if (startedUri == null) {
                    _uiState.update { it.copy(feedback = CameraFeedback.VideoFailed) }
                    return@launch
                }
                _uiState.update {
                    it.copy(isRecordingVideo = true, recordingSeconds = 0, activeHint = null)
                }
                recordingTimerJob?.cancel()
                recordingTimerJob = viewModelScope.launch {
                    while (isActive) {
                        delay(1_000L)
                        _uiState.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                    }
                }
            } finally {
                _uiState.update { it.copy(isTransitioningVideo = false) }
            }
        }
    }

    private fun stopActiveRecordingAsync() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        viewModelScope.launch {
            _uiState.update { it.copy(isTransitioningVideo = true) }
            try {
                // Run blocking GL detach + MediaRecorder.stop() off the Main Thread to eliminate UI jank/ANR.
                val savedUri = withContext(Dispatchers.IO) { stopVideoRecording() }
                _uiState.update {
                    it.copy(
                        isRecordingVideo = false,
                        recordingSeconds = 0,
                        feedback = if (savedUri != null) CameraFeedback.VideoSaved else CameraFeedback.VideoFailed
                    )
                }
            } finally {
                _uiState.update { it.copy(isTransitioningVideo = false) }
            }
        }
    }

    private fun ensureLutHydrated(lutPath: String?) {
        if (lutPath != loadedLutPath || (lutPath != null && _uiState.value.activeLutData == null)) {
            loadActiveLutAsync(lutPath)
        }
    }

    private fun loadActiveLutAsync(lutPath: String?) {
        loadedLutPath = lutPath
        lutLoadJob?.cancel()
        if (lutPath == null) {
            _uiState.update { it.copy(activeLutData = null) }
            return
        }
        lutLoadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadLut(lutPath) }
            if (loadedLutPath == lutPath) {
                _uiState.update { it.copy(activeLutData = loaded) }
            }
        }
    }

    private fun refreshLastPhotoThumbnail(explicitUri: MediaUri? = null) {
        viewModelScope.launch {
            val targetUri = explicitUri ?: runCatching {
                listGalleryPhotos(limit = 1).firstOrNull()?.uri
            }.getOrNull() ?: return@launch
            val thumb = runCatching { loadThumbnail(targetUri) }.getOrNull() ?: return@launch
            _uiState.update { it.copy(lastSavedUri = targetUri, lastPhotoThumbnail = thumb) }
        }
    }
}
