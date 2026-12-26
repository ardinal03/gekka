package com.aex.noctis.ui.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.domain.model.SmartHintAction
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.repository.CameraGateway
import com.aex.noctis.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.noctis.domain.usecase.CaptureGradedPhotoUseCase
import com.aex.noctis.domain.usecase.EvaluateSmartHintUseCase
import com.aex.noctis.domain.usecase.ObserveAppSettingsUseCase
import com.aex.noctis.domain.usecase.ObservePresetsUseCase
import com.aex.noctis.domain.usecase.ResolveShaderGradeUseCase
import com.aex.noctis.domain.usecase.SaveCustomPresetUseCase
import com.aex.noctis.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.noctis.domain.usecase.UpdateAppSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface CameraFeedback {
    data object PhotoSaved : CameraFeedback
    data object CaptureFailed : CameraFeedback
    data class PresetSaved(val name: String) : CameraFeedback
    data object VideoComingInM4 : CameraFeedback
    data object GalleryComingInM4 : CameraFeedback
    data object SettingsComingInM5 : CameraFeedback
}

data class CameraUiState(
    val deviceIdentity: DeviceIdentity,
    val presets: List<CameraPreset> = BuiltInPresets.ALL,
    val activePreset: CameraPreset = BuiltInPresets.LEICA_NATURAL,
    val tweak: SimpleTweak = SimpleTweak.DEFAULT,
    val resolvedGrade: ResolvedShaderGrade,
    val activeLutData: CubeLutData? = null,
    val availableBackLenses: List<LensType> = listOf(LensType.WIDE),
    val hasFrontCamera: Boolean = false,
    val activeLens: LensType = LensType.WIDE,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val activeHint: SmartHint? = null,
    val showStandardModeBanner: Boolean = false,
    val isCapturing: Boolean = false,
    val countdownSeconds: Int = 0,
    val lastSavedUri: MediaUri? = null,
    val isTweakSheetOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val feedback: CameraFeedback? = null
)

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
    private val loadLut: (String) -> CubeLutData?
) : ViewModel() {

    private var signatureFrameConfig = SignatureFrameConfig(enabled = false)
    private var lastBackLens: LensType = LensType.WIDE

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
                hasFrontCamera = caps.hasFrontCamera
            )
        }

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
            }
        }

        viewModelScope.launch {
            observeAppSettings().collect { settings ->
                signatureFrameConfig = settings.signatureFrame
                val desiredPreset = _uiState.value.presets.firstOrNull { it.id == settings.lastSelectedPresetId }
                _uiState.update { state ->
                    val nextActive = desiredPreset ?: state.activePreset
                    state.copy(
                        activePreset = nextActive,
                        resolvedGrade = resolveShaderGrade(nextActive, state.tweak),
                        showStandardModeBanner = deviceIdentity.isStandardFallback &&
                            !settings.standardModeBannerDismissed
                    )
                }
            }
        }

        viewModelScope.launch {
            cameraGateway.sceneMetrics.collect { metrics ->
                val state = _uiState.value
                if (state.isCapturing || state.activeLens == LensType.FRONT) return@collect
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
            respectPreferredLens = respectPreferredLens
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

    fun toggleFavorite(presetId: String) {
        toggleFavoritePreset(presetId)
    }

    fun selectLens(lens: LensType) {
        if (lens != LensType.FRONT) lastBackLens = lens
        cameraGateway.setLens(lens)
        _uiState.update { it.copy(activeLens = lens, activeHint = null) }
    }

    fun flipCamera() {
        val state = _uiState.value
        if (!state.hasFrontCamera) return
        val nextLens = if (state.activeLens == LensType.FRONT) lastBackLens else LensType.FRONT
        selectLens(nextLens)
    }

    fun setCaptureMode(mode: CaptureMode) {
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

    fun openTweakSheet() {
        _uiState.update { it.copy(isTweakSheetOpen = true) }
    }

    fun closeTweakSheet() {
        _uiState.update { it.copy(isTweakSheetOpen = false) }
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

    fun resetTweak() {
        updateTweak { SimpleTweak.DEFAULT }
    }

    fun openSavePresetDialog() {
        _uiState.update { it.copy(isSavePresetDialogOpen = true) }
    }

    fun closeSavePresetDialog() {
        _uiState.update { it.copy(isSavePresetDialogOpen = false) }
    }

    fun confirmSaveCustomPreset(name: String) {
        val state = _uiState.value
        val saved = saveCustomPreset(
            name = name,
            basePreset = state.activePreset,
            tweak = state.tweak
        )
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

    fun onTapToFocus(normalizedX: Float, normalizedY: Float) {
        cameraGateway.triggerTapToFocus(normalizedX, normalizedY)
    }

    fun onShutterClicked() {
        val state = _uiState.value
        if (state.isCapturing) return
        if (state.captureMode == CaptureMode.VIDEO) {
            showFeedback(CameraFeedback.VideoComingInM4)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true) }
            try {
                val delaySec = state.timerOption.seconds
                if (delaySec > 0) {
                    for (remaining in delaySec downTo 1) {
                        _uiState.update { it.copy(countdownSeconds = remaining) }
                        delay(1_000L)
                    }
                    _uiState.update { it.copy(countdownSeconds = 0) }
                }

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
            } finally {
                _uiState.update { it.copy(isCapturing = false, countdownSeconds = 0) }
            }
        }
    }

    fun onGalleryClicked() = showFeedback(CameraFeedback.GalleryComingInM4)

    fun onSettingsClicked() = showFeedback(CameraFeedback.SettingsComingInM5)

    fun clearFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    private fun showFeedback(feedback: CameraFeedback) {
        _uiState.update { it.copy(feedback = feedback) }
    }

    private fun loadActiveLutAsync(lutPath: String?) {
        if (lutPath == null) {
            _uiState.update { it.copy(activeLutData = null) }
            return
        }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadLut(lutPath) }
            _uiState.update { it.copy(activeLutData = loaded) }
        }
    }
}
