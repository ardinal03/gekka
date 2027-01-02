package com.aex.gekka.ui.camera

import android.graphics.Bitmap
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.gekka.domain.usecase.EvaluateSmartHintUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates preset selection, swipe cycling, fine tweaks, optical FX, custom preset saving,
 * async 3D LUT hydration, and LookDrawer thumbnail rendering for [CameraViewModel].
 */
internal class CameraPresetController(
    private val uiState: MutableStateFlow<CameraUiState>,
    private val deviceIdentity: DeviceIdentity,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val toggleFavoritePreset: ToggleFavoritePresetUseCase,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val evaluateSmartHint: EvaluateSmartHintUseCase,
    private val applyPresetToCamera: ApplyPresetToCameraUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val host: Host
) {

    internal interface Host {
        fun nextFeedbackId(): Long
        fun nextSwipeBannerId(): Long
        fun onLastBackLensUpdated(lens: LensType)
        fun onActivePresetTabPersisted(tab: PresetTab)
        fun syncCameraTargetVideoFps()
        fun dismissSwipeWhisper()
    }

    private var lutLoadJob: Job? = null
    private var presetThumbJob: Job? = null
    private var latestRawSnapshot: Bitmap? = null

    @Volatile
    private var loadedLutPath: String? = null

    @Volatile
    var pendingAtomicLutCommit: Boolean = false
        private set

    private var isSavingCustomPreset: Boolean = false
    var hasUserSelectedPreset: Boolean = false
    var hasAppliedInitialPreset: Boolean = false

    fun selectPresetTab(tab: PresetTab) {
        host.onActivePresetTabPersisted(tab)
        uiState.update { it.copy(preset = it.preset.copy(activePresetTab = tab)) }
        if (uiState.value.isLookDrawerOpen) {
            generatePresetThumbnailsForActiveTab()
        }
    }

    fun onLookDrawerSnapshotCaptured(rawSnapshot: Bitmap?) {
        if (rawSnapshot == null || rawSnapshot.isRecycled) return
        presetThumbJob?.cancel()
        latestRawSnapshot = rawSnapshot
        if (uiState.value.isLookDrawerOpen) {
            generatePresetThumbnailsForActiveTab(forceRefreshAll = true)
        }
    }

    fun clearLookDrawerCache() {
        presetThumbJob?.cancel()
        latestRawSnapshot = null
    }

    fun cancelThumbnailJob() {
        presetThumbJob?.cancel()
    }

    fun generatePresetThumbnailsForActiveTab(forceRefreshAll: Boolean = false) {
        val seed = latestRawSnapshot?.takeIf { !it.isRecycled } ?: return
        val state = uiState.value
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
                    uiState.update { current ->
                        current.copy(
                            preset = current.preset.copy(
                                presetThumbnails = (current.preset.presetThumbnails + renderedFirst).toImmutableMap()
                            )
                        )
                    }
                }
            }
            if (secondBatch.isNotEmpty()) {
                val renderedRest = runSuspendCatching {
                    galleryPreviewFacade.renderCameraPresetThumbnails(seed, secondBatch)
                }.getOrDefault(emptyMap())
                if (!isActive || latestRawSnapshot !== seed) return@launch
                if (renderedRest.isNotEmpty()) {
                    uiState.update { current ->
                        current.copy(
                            preset = current.preset.copy(
                                presetThumbnails = (current.preset.presetThumbnails + renderedRest).toImmutableMap()
                            )
                        )
                    }
                }
            }
        }
    }

    fun selectPreset(preset: CameraPreset, respectPreferredLens: Boolean = false) {
        val currentState = uiState.value
        if (currentState.isCapturing) return

        hasUserSelectedPreset = true
        hasAppliedInitialPreset = true
        val prevLens = currentState.activeLens
        val nextTweak = SimpleTweak.DEFAULT
        val nextOpticalFx = preset.defaultOpticalFx.copy(dateStampEnabled = currentState.opticalFx.dateStampEnabled)
        val nextGrade = resolveShaderGrade(preset, nextTweak, nextOpticalFx)

        val lutAlreadyLoaded = preset.lutAssetPath == null ||
            (preset.lutAssetPath == loadedLutPath && currentState.activeLutData != null)

        if (currentState.isRecordingVideo) {
            uiState.update { state ->
                val tabHasPreset = state.activePresetTab.filterPresets(state.presets)
                    .any { it.id == preset.id }
                val nextTab = if (tabHasPreset) state.activePresetTab else PresetTab.tabForPreset(preset)
                host.onActivePresetTabPersisted(nextTab)
                state.copy(
                    preset = state.preset.copy(
                        activePreset = preset,
                        activePresetTab = nextTab,
                        tweak = nextTweak,
                        opticalFx = nextOpticalFx,
                        resolvedGrade = if (lutAlreadyLoaded) nextGrade else state.resolvedGrade,
                        activeLutData = if (preset.lutAssetPath == null) null else state.activeLutData
                    ),
                    overlay = state.overlay.copy(activeHint = null)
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
        if (nextLens != LensType.FRONT) host.onLastBackLensUpdated(nextLens)

        uiState.update { state ->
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
            val nextTab = if (tabHasPreset) state.activePresetTab else PresetTab.tabForPreset(preset)
            host.onActivePresetTabPersisted(nextTab)
            state.copy(
                preset = state.preset.copy(
                    activePreset = preset,
                    activePresetTab = nextTab,
                    tweak = nextTweak,
                    opticalFx = nextOpticalFx,
                    resolvedGrade = if (lutAlreadyLoaded) nextGrade else state.resolvedGrade,
                    activeLutData = if (preset.lutAssetPath == null) null else state.activeLutData
                ),
                optics = state.optics.copy(
                    activeLens = nextLens,
                    currentZoomRatio = nextZoom,
                    exposureOffset = applied.baselineEvSteps,
                    baselineExposureOffset = applied.baselineEvSteps
                ),
                overlay = state.overlay.copy(activeHint = flashPrompt)
            )
        }
        pendingAtomicLutCommit = !lutAlreadyLoaded
        updateAppSettings { it.copy(lastSelectedPresetId = preset.id) }
        host.syncCameraTargetVideoFps()
        loadActiveLutAsync(preset.lutAssetPath, commitGradeOnReady = !lutAlreadyLoaded)
    }

    fun updateOpticalFx(transform: (OpticalFxState) -> OpticalFxState) {
        uiState.update { state ->
            val updated = transform(state.opticalFx)
            state.copy(
                preset = state.preset.copy(
                    opticalFx = updated,
                    resolvedGrade = resolveShaderGrade(state.activePreset, state.tweak, updated)
                )
            )
        }
    }

    fun cyclePresetBySwipe(direction: Int) {
        val state = uiState.value
        if (state.presets.size <= 1) return
        val currentIdx = state.presets.indexOfFirst { it.id == state.activePreset.id }.coerceAtLeast(0)
        val step = if (direction >= 0) 1 else -1
        val nextIdx = (currentIdx + step + state.presets.size) % state.presets.size
        val nextPreset = state.presets[nextIdx]
        if (state.showSwipeWhisper) {
            host.dismissSwipeWhisper()
        }
        selectPreset(nextPreset, respectPreferredLens = false)
        uiState.update {
            it.copy(
                preset = it.preset.copy(
                    presetSwipeBannerName = nextPreset.name,
                    presetSwipeBannerId = host.nextSwipeBannerId()
                )
            )
        }
    }

    fun clearPresetSwipeBanner() = uiState.update {
        it.copy(preset = it.preset.copy(presetSwipeBannerName = null))
    }

    fun toggleFavorite(presetId: String) {
        viewModelScope.launch(ioDispatcher) {
            runSuspendCatching { toggleFavoritePreset(presetId) }
                .onFailure { timber.log.Timber.w(it, "Failed to toggle favorite preset") }
        }
    }

    fun resetFineTweak() {
        uiState.update { state ->
            val reset = state.tweak.copy(brightness = 0f, warmth = 0f, clarity = 0f)
            state.copy(
                preset = state.preset.copy(
                    tweak = reset,
                    resolvedGrade = resolveShaderGrade(state.activePreset, reset, state.opticalFx)
                )
            )
        }
    }

    fun resetTweak() {
        uiState.update { state ->
            val defaultFx = state.activePreset.defaultOpticalFx.copy(
                dateStampEnabled = state.opticalFx.dateStampEnabled
            )
            state.copy(
                preset = state.preset.copy(
                    tweak = SimpleTweak.DEFAULT,
                    opticalFx = defaultFx,
                    resolvedGrade = resolveShaderGrade(state.activePreset, SimpleTweak.DEFAULT, defaultFx)
                )
            )
        }
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        uiState.update { state ->
            val updated = transform(state.tweak).clamped()
            state.copy(
                preset = state.preset.copy(
                    tweak = updated,
                    resolvedGrade = resolveShaderGrade(state.activePreset, updated, state.opticalFx)
                )
            )
        }
    }

    fun confirmSaveCustomPreset(name: String) {
        if (isSavingCustomPreset) return
        isSavingCustomPreset = true
        val state = uiState.value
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
                host.onActivePresetTabPersisted(PresetTab.CUSTOM)
                uiState.update { current ->
                    val updatedPresets = if (current.presets.any { p -> p.id == saved.id }) {
                        current.presets.map { p -> if (p.id == saved.id) saved else p }
                    } else {
                        current.presets + saved
                    }
                    current.copy(
                        preset = current.preset.copy(
                            presets = updatedPresets.toImmutableList(),
                            activePreset = saved,
                            activePresetTab = PresetTab.CUSTOM,
                            tweak = SimpleTweak.DEFAULT,
                            opticalFx = state.opticalFx,
                            resolvedGrade = resolveShaderGrade(saved, SimpleTweak.DEFAULT, state.opticalFx)
                        ),
                        overlay = current.overlay.copy(
                            isSavePresetDialogOpen = false,
                            isTweakSheetOpen = false,
                            feedback = CameraFeedback.PresetSaved(saved.name),
                            feedbackId = host.nextFeedbackId()
                        )
                    )
                }
                if (uiState.value.isLookDrawerOpen) {
                    generatePresetThumbnailsForActiveTab()
                }
                updateAppSettings { it.copy(lastSelectedPresetId = saved.id) }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                timber.log.Timber.w(e, "Failed to save custom preset")
                uiState.update {
                    it.copy(
                        overlay = it.overlay.copy(
                            isSavePresetDialogOpen = false,
                            feedback = CameraFeedback.CaptureFailed,
                            feedbackId = host.nextFeedbackId()
                        )
                    )
                }
            } finally {
                isSavingCustomPreset = false
            }
        }
    }

    fun ensureLutHydrated(lutPath: String?) {
        if (lutPath != loadedLutPath || (lutPath != null && uiState.value.activeLutData == null)) {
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
            uiState.update { state ->
                state.copy(
                    preset = state.preset.copy(
                        activeLutData = null,
                        resolvedGrade = if (commitGradeOnReady) {
                            resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
                        } else {
                            state.resolvedGrade
                        }
                    )
                )
            }
            return
        }
        pendingAtomicLutCommit = commitGradeOnReady
        lutLoadJob = viewModelScope.launch(ioDispatcher) {
            val loaded = galleryPreviewFacade.loadLut(lutPath)
            if (isActive && loadedLutPath == lutPath) {
                pendingAtomicLutCommit = false
                uiState.update { state ->
                    state.copy(
                        preset = state.preset.copy(
                            activeLutData = loaded,
                            resolvedGrade = if (commitGradeOnReady) {
                                resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
                            } else {
                                state.resolvedGrade
                            }
                        )
                    )
                }
            }
        }
    }
}
