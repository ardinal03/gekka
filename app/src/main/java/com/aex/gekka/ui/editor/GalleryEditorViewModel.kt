package com.aex.gekka.ui.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.di.ApplicationScope
import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.EditorCropAspect
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.usecase.DeleteGalleryPhotoUseCase
import com.aex.gekka.domain.usecase.ExportGradedPhotoUseCase
import com.aex.gekka.domain.usecase.ExtractVideoFrameUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.TrimVideoUseCase
import com.aex.gekka.domain.util.rethrowIfCancellation
import com.aex.gekka.domain.util.runSuspendCatching
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class ExternalMediaMeta(
    val isVideo: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L
)

/**
 * ViewModel for the Gekka Gallery Viewer Carousel & Re-Preset Editor.
 * - Opens cleanly in full-screen Preview Carousel (`isEditing = false`) listing all `DCIM/Gekka` shots.
 * - Maintains an OOM-safe LRU bitmap window around the active page for instant zero-flicker swiping.
 * - Transitions on-demand into Re-Preset Edit Mode sharing the exact GLSL shader math as Camera.
 */
@HiltViewModel(assistedFactory = GalleryEditorViewModel.Factory::class)
class GalleryEditorViewModel @AssistedInject constructor(
    private val savedStateHandle: SavedStateHandle,
    @Assisted("sourceUri") sourceUriValue: String,
    private val deviceIdentity: DeviceIdentity,
    @Assisted initialThumbnail: Bitmap?,
    @Assisted("startInEditMode") private val startInEditMode: Boolean,
    @Assisted("initialSeedIsFullPreview") private val initialSeedIsFullPreview: Boolean,
    private val mediaRepository: MediaRepository,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val deleteGalleryPhoto: DeleteGalleryPhotoUseCase,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val toggleFavoritePreset: ToggleFavoritePresetUseCase,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val importCubeLut: ImportCubeLutUseCase,
    private val exportGradedPhoto: ExportGradedPhotoUseCase,
    private val extractVideoFrame: ExtractVideoFrameUseCase,
    private val trimVideo: TrimVideoUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    private val contentUriResolver: ContentUriResolver,
    @ApplicationScope private val teardownScope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val restoredSourceUriStr: String = savedStateHandle.get<String>(KEY_SOURCE_URI)
        ?.takeIf { it.isNotBlank() } ?: sourceUriValue
    private val sourceUri: MediaUri = MediaUri(restoredSourceUriStr)
    private val restoredIsEditMode: Boolean =
        savedStateHandle.get<Boolean>(KEY_IS_EDIT_MODE) ?: startInEditMode
    private val restoredPresetTab: PresetTab = savedStateHandle.get<String>(KEY_ACTIVE_PRESET_TAB)
        ?.let { runCatching { PresetTab.valueOf(it) }.getOrNull() }
        ?: PresetTab.DAILY_PICKS
    private var pendingRestoredPresetId: String? = savedStateHandle.get<String>(KEY_ACTIVE_PRESET_ID)

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("sourceUri") sourceUri: String,
            initialThumbnail: Bitmap? = null,
            @Assisted("startInEditMode") startInEditMode: Boolean = false,
            @Assisted("initialSeedIsFullPreview") initialSeedIsFullPreview: Boolean = false
        ): GalleryEditorViewModel
    }

    private var isDeletingPhoto: Boolean = false
    private var sourceDateTakenMs: Long? = null
    private val feedbackSeq = AtomicLong(0L)
    private var nextExternalId: Long = -1L
    private val historyManager = EditorHistoryManager()
    private var isSavingCustomPreset: Boolean = false
    private var hasCustomizedOpticalFx: Boolean = false

    private val _uiState = MutableStateFlow(
        buildInitialUiState(
            sourceUri = sourceUri,
            deviceIdentity = deviceIdentity,
            initialThumbnail = initialThumbnail
        )
    )
    val uiState: StateFlow<GalleryEditorUiState> = _uiState.asStateFlow()

    private val previewRenderer = EditorPreviewRenderer(
        uiState = _uiState,
        deviceIdentity = deviceIdentity,
        resolveShaderGrade = resolveShaderGrade,
        galleryPreviewFacade = galleryPreviewFacade,
        ioDispatcher = ioDispatcher,
        viewModelScope = viewModelScope,
        getSourceDateTakenMs = { sourceDateTakenMs }
    )

    private val carouselLoader = GalleryCarouselLoader(
        uiState = _uiState,
        listGalleryPhotos = listGalleryPhotos,
        galleryPreviewFacade = galleryPreviewFacade,
        contentUriResolver = contentUriResolver,
        ioDispatcher = ioDispatcher,
        viewModelScope = viewModelScope
    )

    private fun buildInitialUiState(
        sourceUri: MediaUri,
        deviceIdentity: DeviceIdentity,
        initialThumbnail: Bitmap?
    ): GalleryEditorUiState {
        val validThumb = initialThumbnail?.takeUnless { it.isRecycled }
        if (restoredIsEditMode) {
            return GalleryEditorUiState(
                sourceUri = sourceUri,
                deviceIdentity = deviceIdentity,
                isEditing = true,
                activePresetTab = restoredPresetTab,
                isLoadingGallery = false,
                originalBitmap = validThumb,
                gradedBitmap = validThumb,
                isLoadingPhoto = validThumb == null,
                opticalFx = OpticalFxState.OFF
            )
        }
        if (validThumb == null || sourceUri.value.isBlank()) {
            return GalleryEditorUiState(
                sourceUri = sourceUri,
                deviceIdentity = deviceIdentity,
                activePresetTab = restoredPresetTab
            )
        }
        val seedItem = GalleryPhotoItem(
            id = 0L,
            uri = sourceUri,
            displayName = "",
            dateTakenMs = 0L,
            width = validThumb.width,
            height = validThumb.height,
            isVideo = sourceUri.value.contains("/video/")
        )
        return GalleryEditorUiState(
            sourceUri = sourceUri,
            deviceIdentity = deviceIdentity,
            activePresetTab = restoredPresetTab,
            galleryPhotos = persistentListOf(seedItem),
            currentPhotoIndex = 0,
            isLoadingGallery = false,
            thumbnailBitmaps = persistentMapOf(sourceUri.value to validThumb)
        )
    }

    init {
        savedStateHandle[KEY_SOURCE_URI] = sourceUri.value
        savedStateHandle[KEY_IS_EDIT_MODE] = restoredIsEditMode
        savedStateHandle[KEY_ACTIVE_PRESET_TAB] = restoredPresetTab.name

        viewModelScope.launch {
            val initialSettings = observeAppSettings().first()
            _uiState.update { state ->
                if (state.hasAppliedEdit) {
                    state
                } else {
                    state.copy(signatureFrame = initialSettings.signatureFrame.copy(enabled = false))
                }
            }
        }

        viewModelScope.launch {
            observePresets().collect { presetList ->
                val currentActive = _uiState.value.activePreset
                val restoredPreset = pendingRestoredPresetId?.let { restoredId ->
                    pendingRestoredPresetId = null
                    presetList.firstOrNull { it.id == restoredId }
                }
                val resolvedActive = restoredPreset ?: if (currentActive.isOriginal) {
                    CameraPreset.ORIGINAL
                } else {
                    presetList.firstOrNull { it.id == currentActive.id } ?: CameraPreset.ORIGINAL
                }
                val didRestorePreset = restoredPreset != null && !restoredPreset.isOriginal
                _uiState.update { state ->
                    val nextTab = if (state.activePresetTab == PresetTab.CUSTOM &&
                        PresetTab.CUSTOM !in PresetTab.visibleTabs(presetList)
                    ) {
                        PresetTab.DAILY_PICKS
                    } else {
                        state.activePresetTab
                    }
                    savedStateHandle[KEY_ACTIVE_PRESET_TAB] = nextTab.name
                    state.copy(
                        presets = presetList.toImmutableList(),
                        activePreset = resolvedActive,
                        activePresetTab = nextTab,
                        hasAppliedEdit = state.hasAppliedEdit || didRestorePreset
                    )
                }
                if (didRestorePreset && _uiState.value.originalBitmap != null) {
                    previewRenderer.schedulePreviewRender(debounceMs = 0L)
                }
            }
        }

        if (restoredIsEditMode) {
            if (initialSeedIsFullPreview && _uiState.value.originalBitmap != null) {
                viewModelScope.launch {
                    sourceDateTakenMs = galleryPreviewFacade.loadPhotoDateTakenMs(sourceUri)
                }
                previewRenderer.generateEditorPresetThumbnailsForActiveTab()
            } else {
                loadPhotoInternal(sourceUri)
            }
        } else {
            if (sourceUri.value.isNotBlank()) {
                carouselLoader.preloadInitialSeedPreview(sourceUri)
            }
            loadGalleryCarousel(focusUri = sourceUri)
        }
    }

    fun refreshGalleryFromDisk(focusUri: MediaUri? = null, showSavedFeedback: Boolean = false) {
        if (startInEditMode) return
        val target = focusUri ?: _uiState.value.sourceUri
        if (showSavedFeedback) {
            _uiState.update {
                it.copy(
                    feedback = EditorFeedback.ExportSaved,
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
        }
        loadGalleryCarousel(focusUri = target)
    }

    fun emitFeedback(feedback: EditorFeedback) {
        _uiState.update { it.copy(feedback = feedback, feedbackId = feedbackSeq.incrementAndGet()) }
    }

    private fun loadGalleryCarousel(focusUri: MediaUri) =
        carouselLoader.loadGalleryCarousel(focusUri) { dateMs ->
            sourceDateTakenMs = dateMs
        }

    fun onGalleryPageSelected(index: Int) {
        val state = _uiState.value
        val item = state.galleryPhotos.getOrNull(index) ?: return
        if (index == state.currentPhotoIndex && state.sourceUri == item.uri) return

        val cached = state.previewBitmaps[item.uri.value]
        val hasAnyFrame = cached != null || state.thumbnailBitmaps.containsKey(item.uri.value)
        sourceDateTakenMs = item.dateTakenMs
        savedStateHandle[KEY_SOURCE_URI] = item.uri.value
        _uiState.update {
            it.copy(
                currentPhotoIndex = index,
                sourceUri = item.uri,
                originalBitmap = cached,
                gradedBitmap = cached,
                isLoadingPhoto = cached == null,
                loadFailed = false,
                hasAppliedEdit = false,
                isComparingOriginal = false
            )
        }
        carouselLoader.preloadCarouselWindow(index, debounceMs = if (hasAnyFrame) 55L else 0L)
    }

    fun ensureThumbnailLoaded(uri: MediaUri) = carouselLoader.ensureThumbnailLoaded(uri)

    fun enterEditMode() {
        val state = _uiState.value
        val activeItem = state.galleryPhotos.getOrNull(state.currentPhotoIndex)
        if (activeItem?.isVideo == true) return
        val uri = activeItem?.uri ?: state.sourceUri
        val cached = state.previewBitmaps[uri.value] ?: state.originalBitmap
        historyManager.clear()
        hasCustomizedOpticalFx = false
        savedStateHandle[KEY_IS_EDIT_MODE] = true
        savedStateHandle[KEY_SOURCE_URI] = uri.value

        _uiState.update {
            it.copy(
                isEditing = true,
                sourceUri = uri,
                originalBitmap = cached,
                gradedBitmap = cached,
                isLoadingPhoto = cached == null,
                loadFailed = false,
                hasAppliedEdit = false,
                canUndo = false,
                canRedo = false,
                isComparingOriginal = false,
                tweak = SimpleTweak.DEFAULT,
                opticalFx = OpticalFxState.OFF,
                signatureFrame = it.signatureFrame.copy(enabled = false)
            )
        }
        if (cached == null) {
            loadPhotoInternal(uri)
        }
    }

    fun exitEditMode() {
        previewRenderer.cancelPreviewRender()
        historyManager.clear()
        hasCustomizedOpticalFx = false
        savedStateHandle[KEY_IS_EDIT_MODE] = false
        savedStateHandle[KEY_ACTIVE_PRESET_ID] = CameraPreset.ORIGINAL.id
        val state = _uiState.value
        val cached = state.previewBitmaps[state.sourceUri.value] ?: state.originalBitmap
        _uiState.update {
            it.copy(
                isEditing = false,
                originalBitmap = cached,
                gradedBitmap = cached,
                hasAppliedEdit = false,
                canUndo = false,
                canRedo = false,
                isComparingOriginal = false,
                isTweakSheetOpen = false,
                isSavePresetDialogOpen = false,
                tweak = SimpleTweak.DEFAULT,
                opticalFx = OpticalFxState.OFF,
                signatureFrame = it.signatureFrame.copy(enabled = false)
            )
        }
    }

    fun loadNewSourcePhoto(newUri: MediaUri) {
        previewRenderer.cancelAll()
        carouselLoader.cancelAll()
        historyManager.clear()
        hasCustomizedOpticalFx = false
        savedStateHandle[KEY_SOURCE_URI] = newUri.value
        savedStateHandle[KEY_ACTIVE_PRESET_ID] = CameraPreset.ORIGINAL.id

        val state = _uiState.value
        val existingIdx = state.galleryPhotos.indexOfFirst { it.uri == newUri }
        if (existingIdx >= 0) {
            val cached = state.previewBitmaps[newUri.value]
            sourceDateTakenMs = state.galleryPhotos[existingIdx].dateTakenMs
            _uiState.update {
                it.copy(
                    currentPhotoIndex = existingIdx,
                    galleryFocusEpoch = carouselLoader.nextFocusEpoch(),
                    sourceUri = newUri,
                    originalBitmap = cached,
                    gradedBitmap = cached,
                    presetThumbnails = persistentMapOf(),
                    isLoadingPhoto = cached == null,
                    loadFailed = false,
                    hasAppliedEdit = false,
                    canUndo = false,
                    canRedo = false,
                    isComparingOriginal = false,
                    lastExportedUri = null,
                    activePreset = CameraPreset.ORIGINAL,
                    tweak = SimpleTweak.DEFAULT,
                    opticalFx = OpticalFxState.OFF,
                    cropTransform = PhotoCropTransform.IDENTITY,
                    signatureFrame = it.signatureFrame.copy(enabled = false)
                )
            }
            if (cached == null) {
                loadPhotoInternal(newUri)
            } else if (state.isEditing) {
                previewRenderer.generateEditorPresetThumbnailsForActiveTab()
            }
            carouselLoader.preloadCarouselWindow(existingIdx)
            return
        }

        viewModelScope.launch {
            val dateMs = galleryPreviewFacade.loadPhotoDateTakenMs(newUri) ?: System.currentTimeMillis()
            val meta = withContext(ioDispatcher) { contentUriResolver.resolveExternalMediaInfo(newUri.value) }
            val externalItem = GalleryPhotoItem(
                id = nextExternalId--,
                uri = newUri,
                displayName = contentUriResolver.resolveDisplayName(newUri.value).orEmpty(),
                dateTakenMs = dateMs,
                width = meta?.width ?: 0,
                height = meta?.height ?: 0,
                isVideo = meta?.isVideo == true,
                durationMs = meta?.durationMs ?: 0L
            )
            sourceDateTakenMs = dateMs
            _uiState.update { current ->
                current.copy(
                    galleryPhotos = (listOf(externalItem) + current.galleryPhotos).toImmutableList(),
                    currentPhotoIndex = 0,
                    galleryFocusEpoch = carouselLoader.nextFocusEpoch(),
                    sourceUri = newUri,
                    originalBitmap = null,
                    gradedBitmap = null,
                    presetThumbnails = persistentMapOf(),
                    isLoadingPhoto = true,
                    loadFailed = false,
                    hasAppliedEdit = false,
                    canUndo = false,
                    canRedo = false,
                    isComparingOriginal = false,
                    lastExportedUri = null,
                    activePreset = CameraPreset.ORIGINAL,
                    tweak = SimpleTweak.DEFAULT,
                    opticalFx = OpticalFxState.OFF,
                    cropTransform = PhotoCropTransform.IDENTITY,
                    signatureFrame = current.signatureFrame.copy(enabled = false)
                )
            }
            if (_uiState.value.isEditing) {
                loadPhotoInternal(newUri)
            } else {
                carouselLoader.preloadCarouselWindow(0)
            }
        }
    }

    private fun loadPhotoInternal(uri: MediaUri) =
        carouselLoader.loadPhotoInternal(
            uri = uri,
            onSourceDateTakenUpdated = { sourceDateTakenMs = it },
            onNeedsRerender = { previewRenderer.schedulePreviewRender(debounceMs = 0L) },
            onReadyForThumbnails = { previewRenderer.generateEditorPresetThumbnailsForActiveTab() }
        )

    fun selectPresetTab(tab: PresetTab) {
        savedStateHandle[KEY_ACTIVE_PRESET_TAB] = tab.name
        _uiState.update { it.copy(activePresetTab = tab) }
        if (_uiState.value.isEditing) {
            previewRenderer.generateEditorPresetThumbnailsForActiveTab()
        }
    }

    fun selectPreset(preset: CameraPreset) {
        val current = _uiState.value
        if (preset.isOriginal) {
            if (current.activePreset.isOriginal) return
            historyManager.push(captureSnapshot(_uiState.value))
            val nextTweak = current.tweak.copy(intensity = 1.0f)
            val nextFx = if (hasCustomizedOpticalFx) {
                current.opticalFx
            } else {
                OpticalFxState.OFF.copy(dateStampEnabled = current.opticalFx.dateStampEnabled)
            }
            val stillHasEdits = hasNonDefaultEdits(
                preset = CameraPreset.ORIGINAL,
                tweak = nextTweak,
                opticalFx = nextFx,
                signatureFrame = current.signatureFrame,
                cropTransform = current.cropTransform
            )
            savedStateHandle[KEY_ACTIVE_PRESET_ID] = CameraPreset.ORIGINAL.id
            _uiState.update { state ->
                state.copy(
                    activePreset = CameraPreset.ORIGINAL,
                    tweak = nextTweak,
                    opticalFx = nextFx,
                    hasAppliedEdit = stillHasEdits,
                    gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                    canUndo = historyManager.canUndo,
                    canRedo = false
                )
            }
            if (stillHasEdits) {
                previewRenderer.schedulePreviewRender(debounceMs = 0L)
            } else {
                previewRenderer.cancelPreviewRender()
            }
            return
        }
        historyManager.push(captureSnapshot(_uiState.value))
        var tabChanged = false
        savedStateHandle[KEY_ACTIVE_PRESET_ID] = preset.id
        _uiState.update {
            val preservedTweak = it.tweak.copy(intensity = 1.0f)
            val resolvedFx = if (hasCustomizedOpticalFx) {
                it.opticalFx
            } else {
                preset.defaultOpticalFx.copy(dateStampEnabled = it.opticalFx.dateStampEnabled)
            }
            val tabHasPreset = it.activePresetTab.filterPresets(it.presets).any { p -> p.id == preset.id }
            val resolvedTab = if (tabHasPreset) it.activePresetTab else PresetTab.tabForPreset(preset)
            tabChanged = resolvedTab != it.activePresetTab
            if (tabChanged) savedStateHandle[KEY_ACTIVE_PRESET_TAB] = resolvedTab.name
            it.copy(
                activePreset = preset,
                activePresetTab = resolvedTab,
                tweak = preservedTweak,
                opticalFx = resolvedFx,
                hasAppliedEdit = true,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (tabChanged && _uiState.value.isEditing) {
            previewRenderer.generateEditorPresetThumbnailsForActiveTab()
        }
        previewRenderer.schedulePreviewRender(debounceMs = 0L)
    }

    private fun hasNonDefaultEdits(
        preset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState,
        signatureFrame: SignatureFrameConfig,
        cropTransform: PhotoCropTransform = PhotoCropTransform.IDENTITY
    ): Boolean = !preset.isOriginal ||
        !cropTransform.isIdentity ||
        abs(tweak.brightness) > 0.005f ||
        abs(tweak.warmth) > 0.005f ||
        abs(tweak.clarity) > 0.005f ||
        opticalFx.grain != GrainLevel.OFF ||
        opticalFx.glowEnabled ||
        opticalFx.dateStampEnabled ||
        signatureFrame.enabled

    fun cycleGrainLevel() {
        historyManager.push(captureSnapshot(_uiState.value))
        hasCustomizedOpticalFx = true
        var stillHasEdits = false
        _uiState.update { state ->
            val nextFx = state.opticalFx.copy(grain = state.opticalFx.grain.next())
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = state.tweak,
                opticalFx = nextFx,
                signatureFrame = state.signatureFrame,
                cropTransform = state.cropTransform
            )
            state.copy(
                opticalFx = nextFx,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun toggleGlow() {
        historyManager.push(captureSnapshot(_uiState.value))
        hasCustomizedOpticalFx = true
        var stillHasEdits = false
        _uiState.update { state ->
            val nextFx = state.opticalFx.copy(glowEnabled = !state.opticalFx.glowEnabled)
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = state.tweak,
                opticalFx = nextFx,
                signatureFrame = state.signatureFrame,
                cropTransform = state.cropTransform
            )
            state.copy(
                opticalFx = nextFx,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun toggleDateStamp() {
        historyManager.push(captureSnapshot(_uiState.value))
        var stillHasEdits = false
        _uiState.update { state ->
            val nextFx = state.opticalFx.copy(dateStampEnabled = !state.opticalFx.dateStampEnabled)
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = state.tweak,
                opticalFx = nextFx,
                signatureFrame = state.signatureFrame,
                cropTransform = state.cropTransform
            )
            state.copy(
                opticalFx = nextFx,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun toggleFavorite(presetId: String) {
        viewModelScope.launch(ioDispatcher) { toggleFavoritePreset(presetId) }
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        val currentState = _uiState.value
        val candidateTweak = transform(currentState.tweak).clamped()
        if (candidateTweak == currentState.tweak) return
        historyManager.pushCoalescedTweak(captureSnapshot(_uiState.value), System.currentTimeMillis())
        var stillHasEdits = false
        _uiState.update { state ->
            val nextTweak = transform(state.tweak).clamped()
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = nextTweak,
                opticalFx = state.opticalFx,
                signatureFrame = state.signatureFrame,
                cropTransform = state.cropTransform
            )
            state.copy(
                tweak = nextTweak,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun resetTweak() {
        historyManager.push(captureSnapshot(_uiState.value))
        var stillHasEdits = false
        _uiState.update { state ->
            val nextTweak = state.tweak.copy(brightness = 0f, warmth = 0f, clarity = 0f)
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = nextTweak,
                opticalFx = state.opticalFx,
                signatureFrame = state.signatureFrame,
                cropTransform = state.cropTransform
            )
            state.copy(
                tweak = nextTweak,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun setSignatureFrame(enabled: Boolean, style: SignatureFrameStyle) {
        val current = _uiState.value.signatureFrame
        val next = current.copy(enabled = enabled, style = style)
        if (next == current) return
        historyManager.push(captureSnapshot(_uiState.value))
        var stillHasEdits = false
        _uiState.update { state ->
            stillHasEdits = hasNonDefaultEdits(
                preset = state.activePreset,
                tweak = state.tweak,
                opticalFx = state.opticalFx,
                signatureFrame = next,
                cropTransform = state.cropTransform
            )
            state.copy(
                signatureFrame = next,
                hasAppliedEdit = stillHasEdits,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) previewRenderer.schedulePreviewRender(debounceMs = 0L) else previewRenderer.cancelPreviewRender()
    }

    fun setCropAspect(aspect: EditorCropAspect) {
        val current = _uiState.value.cropTransform
        if (current.aspect == aspect) return
        historyManager.push(captureSnapshot(_uiState.value))
        applyCropUpdate(current.copy(aspect = aspect).normalized(), debounceMs = 0L)
    }

    fun rotatePhotoClockwise() {
        val current = _uiState.value.cropTransform
        historyManager.push(captureSnapshot(_uiState.value))
        applyCropUpdate(current.rotatedClockwise().normalized(), debounceMs = 0L)
    }

    fun flipPhotoHorizontally() {
        val current = _uiState.value.cropTransform
        historyManager.push(captureSnapshot(_uiState.value))
        applyCropUpdate(current.flippedHorizontally().normalized(), debounceMs = 0L)
    }

    fun setStraightenDegrees(degrees: Float) {
        val current = _uiState.value.cropTransform
        val next = current.copy(straightenDegrees = degrees).normalized()
        if (next == current) return
        historyManager.pushCoalescedTweak(captureSnapshot(_uiState.value), System.currentTimeMillis())
        applyCropUpdate(next, debounceMs = 0L)
    }

    fun resetCropTransform() {
        val current = _uiState.value.cropTransform
        if (current.isIdentity) return
        historyManager.push(captureSnapshot(_uiState.value))
        applyCropUpdate(PhotoCropTransform.IDENTITY, debounceMs = 0L)
    }

    private fun applyCropUpdate(nextCrop: PhotoCropTransform, debounceMs: Long) {
        val s = _uiState.value
        val stillHasEdits = hasNonDefaultEdits(
            preset = s.activePreset,
            tweak = s.tweak,
            opticalFx = s.opticalFx,
            signatureFrame = s.signatureFrame,
            cropTransform = nextCrop
        )
        _uiState.update { state ->
            state.copy(
                cropTransform = nextCrop,
                hasAppliedEdit = stillHasEdits,
                isComparingOriginal = if (!nextCrop.isIdentity) false else state.isComparingOriginal,
                gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
        if (stillHasEdits) {
            previewRenderer.schedulePreviewRender(debounceMs = debounceMs)
        } else {
            previewRenderer.cancelPreviewRender()
        }
    }

    fun undo() {
        val previous = historyManager.undo(captureSnapshot(_uiState.value)) ?: return
        applySnapshot(previous)
    }

    fun redo() {
        val next = historyManager.redo(captureSnapshot(_uiState.value)) ?: return
        applySnapshot(next)
    }

    fun revertAllEdits() {
        val state = _uiState.value
        if (!state.hasAppliedEdit) return
        historyManager.push(captureSnapshot(state))
        hasCustomizedOpticalFx = false
        previewRenderer.cancelPreviewRender()
        historyManager.resetTweakWindow()
        savedStateHandle[KEY_ACTIVE_PRESET_ID] = CameraPreset.ORIGINAL.id
        _uiState.update { current ->
            current.copy(
                activePreset = CameraPreset.ORIGINAL,
                tweak = SimpleTweak.DEFAULT,
                opticalFx = OpticalFxState.OFF,
                signatureFrame = current.signatureFrame.copy(enabled = false),
                cropTransform = PhotoCropTransform.IDENTITY,
                gradedBitmap = current.originalBitmap,
                hasAppliedEdit = false,
                isComparingOriginal = false,
                canUndo = historyManager.canUndo,
                canRedo = false
            )
        }
    }

    private fun captureSnapshot(state: GalleryEditorUiState): EditSnapshot = EditSnapshot(
        preset = state.activePreset,
        activeTab = state.activePresetTab,
        tweak = state.tweak,
        opticalFx = state.opticalFx,
        signatureFrame = state.signatureFrame,
        cropTransform = state.cropTransform,
        hasAppliedEdit = state.hasAppliedEdit,
        hasCustomizedOpticalFx = hasCustomizedOpticalFx
    )

    private fun applySnapshot(snapshot: EditSnapshot) {
        hasCustomizedOpticalFx = snapshot.hasCustomizedOpticalFx
        savedStateHandle[KEY_ACTIVE_PRESET_ID] = snapshot.preset.id
        savedStateHandle[KEY_ACTIVE_PRESET_TAB] = snapshot.activeTab.name
        _uiState.update { state ->
            state.copy(
                activePreset = snapshot.preset,
                activePresetTab = snapshot.activeTab,
                tweak = snapshot.tweak,
                opticalFx = snapshot.opticalFx,
                signatureFrame = snapshot.signatureFrame,
                cropTransform = snapshot.cropTransform,
                hasAppliedEdit = snapshot.hasAppliedEdit,
                gradedBitmap = if (snapshot.hasAppliedEdit) state.gradedBitmap else state.originalBitmap,
                canUndo = historyManager.canUndo,
                canRedo = historyManager.canRedo
            )
        }
        if (_uiState.value.isEditing) {
            previewRenderer.generateEditorPresetThumbnailsForActiveTab()
        }
        if (snapshot.hasAppliedEdit) {
            previewRenderer.schedulePreviewRender(debounceMs = 0L)
        } else {
            previewRenderer.cancelPreviewRender()
        }
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    fun openInfoSheet() {
        val uri = _uiState.value.sourceUri
        _uiState.update { it.copy(isInfoSheetOpen = true, activePhotoSizeBytes = null) }
        viewModelScope.launch {
            val bytes = withContext(ioDispatcher) { contentUriResolver.resolveFileSizeBytes(uri.value) }
            if (_uiState.value.sourceUri == uri) {
                _uiState.update { it.copy(activePhotoSizeBytes = bytes) }
            }
        }
    }

    fun closeInfoSheet() = _uiState.update { it.copy(isInfoSheetOpen = false) }

    fun deleteActiveGekkaPhoto(onGalleryBecameEmpty: () -> Unit) {
        if (isDeletingPhoto) return
        val initialState = _uiState.value
        val active = initialState.galleryPhotos.getOrNull(initialState.currentPhotoIndex) ?: return
        val isExternal = active.id < 0L
        isDeletingPhoto = true

        viewModelScope.launch {
            try {
                if (!isExternal) {
                    val deleted = deleteGalleryPhoto(active.uri)
                    if (!deleted) {
                        _uiState.update {
                            it.copy(
                                feedback = if (active.isVideo) {
                                    EditorFeedback.VideoDeleteFailed
                                } else {
                                    EditorFeedback.DeleteFailed
                                },
                                feedbackId = feedbackSeq.incrementAndGet()
                            )
                        }
                        return@launch
                    }
                }

                val latestState = _uiState.value
                val removedIdx = latestState.galleryPhotos.indexOfFirst { it.uri == active.uri }
                    .takeIf { it >= 0 } ?: latestState.currentPhotoIndex
                val updatedList = latestState.galleryPhotos.filterNot { it.uri == active.uri }
                if (updatedList.isEmpty()) {
                    _uiState.update { it.copy(isInfoSheetOpen = false) }
                    onGalleryBecameEmpty()
                    return@launch
                }

                val nextIndex = removedIdx.coerceIn(0, updatedList.lastIndex)
                val nextItem = updatedList[nextIndex]
                val cached = _uiState.value.previewBitmaps[nextItem.uri.value]
                sourceDateTakenMs = nextItem.dateTakenMs
                savedStateHandle[KEY_SOURCE_URI] = nextItem.uri.value
                _uiState.update { st ->
                    st.copy(
                        galleryPhotos = updatedList.toImmutableList(),
                        currentPhotoIndex = nextIndex,
                        galleryFocusEpoch = carouselLoader.nextFocusEpoch(),
                        sourceUri = nextItem.uri,
                        originalBitmap = cached,
                        gradedBitmap = cached,
                        isLoadingPhoto = cached == null,
                        isInfoSheetOpen = false,
                        previewBitmaps = (st.previewBitmaps - active.uri.value).toImmutableMap(),
                        thumbnailBitmaps = (st.thumbnailBitmaps - active.uri.value).toImmutableMap(),
                        feedback = when {
                            isExternal -> EditorFeedback.RemovedFromPreview
                            active.isVideo -> EditorFeedback.VideoDeleted
                            else -> EditorFeedback.PhotoDeleted
                        },
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                carouselLoader.preloadCarouselWindow(nextIndex)
            } finally {
                isDeletingPhoto = false
            }
        }
    }

    fun openTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = true) }
    fun closeTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = false) }
    fun openSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = true) }
    fun closeSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = false) }
    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    fun openVideoTrim() {
        val state = _uiState.value
        val active = state.galleryPhotos.getOrNull(state.currentPhotoIndex) ?: return
        if (!active.isVideo || state.isSavingTrim) return
        _uiState.update { it.copy(isTrimmingVideo = true) }
    }

    fun closeVideoTrim() {
        if (_uiState.value.isSavingTrim) return
        _uiState.update { it.copy(isTrimmingVideo = false) }
    }

    suspend fun loadTrimTimelineStrip(videoUri: MediaUri, durationMs: Long): List<Bitmap> =
        withContext(ioDispatcher) {
            runSuspendCatching { galleryPreviewFacade.loadVideoTimelineStrip(videoUri, durationMs) }
                .getOrDefault(emptyList())
        }

    fun trimActiveVideo(
        startMs: Long,
        endMs: Long,
        totalDurationMs: Long,
        keepAudio: Boolean,
        onSaved: (MediaUri) -> Unit = {}
    ) {
        val state = _uiState.value
        if (state.isSavingTrim) return
        val active = state.galleryPhotos.getOrNull(state.currentPhotoIndex) ?: return
        if (!active.isVideo) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_TRIM_STORAGE_BYTES)) {
            _uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
            return
        }
        _uiState.update { it.copy(isSavingTrim = true) }
        viewModelScope.launch {
            val savedUri = withContext(ioDispatcher) {
                trimVideo(
                    VideoTrimRequest(
                        sourceUri = active.uri,
                        startMs = startMs,
                        endMs = endMs,
                        totalDurationMs = totalDurationMs,
                        keepAudio = keepAudio
                    )
                )
            }
            _uiState.update {
                it.copy(
                    isSavingTrim = false,
                    isTrimmingVideo = if (savedUri != null) false else it.isTrimmingVideo,
                    feedback = if (savedUri != null) {
                        EditorFeedback.VideoTrimSaved
                    } else {
                        EditorFeedback.VideoTrimFailed
                    },
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
            if (savedUri != null) {
                refreshGalleryFromDisk(focusUri = savedUri, showSavedFeedback = false)
                onSaved(savedUri)
            }
        }
    }

    fun grabVideoFrame(videoUri: MediaUri, positionMs: Long) {
        if (_uiState.value.isGrabbingVideoFrame) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_EXPORT_STORAGE_BYTES)) {
            _uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
            return
        }
        _uiState.update { it.copy(isGrabbingVideoFrame = true) }
        viewModelScope.launch {
            val savedUri = withContext(ioDispatcher) {
                extractVideoFrame(videoUri, positionMs)
            }
            _uiState.update {
                it.copy(
                    isGrabbingVideoFrame = false,
                    feedback = if (savedUri != null) {
                        EditorFeedback.VideoFrameSaved
                    } else {
                        EditorFeedback.VideoFrameFailed
                    },
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
            if (savedUri != null) {
                // Keep user on their current video while refreshing the filmstrip so the grabbed frame appears cleanly
                refreshGalleryFromDisk(focusUri = videoUri, showSavedFeedback = false)
            }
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
                historyManager.push(captureSnapshot(_uiState.value))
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
                        hasAppliedEdit = true,
                        canUndo = historyManager.canUndo,
                        canRedo = false,
                        isSavePresetDialogOpen = false,
                        isTweakSheetOpen = false,
                        feedback = EditorFeedback.PresetSaved(saved.name),
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                previewRenderer.generateEditorPresetThumbnailsForActiveTab()
                previewRenderer.schedulePreviewRender(debounceMs = 0L)
            } catch (e: Throwable) {
                e.rethrowIfCancellation()
                Timber.w(e, "Failed to save custom preset from editor")
                _uiState.update {
                    it.copy(
                        isSavePresetDialogOpen = false,
                        feedback = EditorFeedback.PresetSaveFailed,
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
            } finally {
                isSavingCustomPreset = false
            }
        }
    }

    fun importCubeLutFromUri(uriString: String, displayName: String? = null) {
        viewModelScope.launch {
            val imported = withContext(ioDispatcher) {
                runSuspendCatching {
                    val stream = contentUriResolver.openInputStream(uriString) ?: return@runSuspendCatching null
                    val resolvedName = displayName ?: contentUriResolver.resolveDisplayName(uriString)
                    stream.use { importCubeLut(resolvedName, it) }
                }.getOrNull()
            }
            if (imported != null) {
                historyManager.push(captureSnapshot(_uiState.value))
                _uiState.update {
                    it.copy(
                        activePreset = imported,
                        activePresetTab = PresetTab.CUSTOM,
                        tweak = SimpleTweak.DEFAULT,
                        opticalFx = imported.defaultOpticalFx,
                        hasAppliedEdit = true,
                        canUndo = historyManager.canUndo,
                        canRedo = false,
                        feedback = EditorFeedback.LutImported(imported.name),
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                previewRenderer.schedulePreviewRender(debounceMs = 0L)
            } else {
                _uiState.update {
                    it.copy(
                        feedback = EditorFeedback.LutImportFailed,
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
            }
        }
    }

    fun exportToGallery() {
        val state = _uiState.value
        if (state.isExporting || state.originalBitmap == null) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_EXPORT_STORAGE_BYTES)) {
            _uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = feedbackSeq.incrementAndGet()
                )
            }
            return
        }
        // Flip isExporting synchronously on the calling thread to block rapid double-tap duplicates
        _uiState.update { it.copy(isExporting = true) }
        val exportScope = teardownScope
        exportScope.launch {
            try {
                val dateStampText = if (state.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format(sourceDateTakenMs ?: System.currentTimeMillis())
                } else {
                    null
                }
                val exported = withContext(NonCancellable) {
                    exportGradedPhoto(
                        sourceUri = state.sourceUri,
                        preset = state.activePreset,
                        tweak = state.tweak,
                        frameConfig = state.signatureFrame,
                        deviceMarketingName = deviceIdentity.marketingName,
                        opticalFx = state.opticalFx,
                        dateStampText = dateStampText,
                        cropTransform = state.cropTransform
                    )
                }
                _uiState.update {
                    it.copy(
                        hasAppliedEdit = if (exported != null) false else it.hasAppliedEdit,
                        lastExportedUri = exported ?: it.lastExportedUri,
                        feedback = if (exported != null) EditorFeedback.ExportSaved else EditorFeedback.ExportFailed,
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                if (exported != null && !startInEditMode) {
                    refreshGekkaGalleryAfterExport()
                }
            } finally {
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    private fun refreshGekkaGalleryAfterExport() {
        viewModelScope.launch {
            val refreshed = withContext(ioDispatcher) {
                runSuspendCatching { listGalleryPhotos(limit = GalleryCarouselLoader.MAX_GALLERY_ITEMS) }.getOrDefault(emptyList())
            }
            if (refreshed.isEmpty()) return@launch
            val currentUri = _uiState.value.sourceUri
            val newIndex = refreshed.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
            _uiState.update { it.copy(galleryPhotos = refreshed.toImmutableList(), currentPhotoIndex = newIndex) }
        }
    }

    override fun onCleared() {
        previewRenderer.cancelAll()
        carouselLoader.cancelAll()
        _uiState.update {
            it.copy(
                gradedBitmap = null,
                originalBitmap = null,
                previewBitmaps = persistentMapOf(),
                thumbnailBitmaps = persistentMapOf()
            )
        }
    }

    private companion object {
        const val KEY_SOURCE_URI = "editor_source_uri"
        const val KEY_IS_EDIT_MODE = "editor_is_edit_mode"
        const val KEY_ACTIVE_PRESET_ID = "editor_active_preset_id"
        const val KEY_ACTIVE_PRESET_TAB = "editor_active_preset_tab"
        const val MIN_EXPORT_STORAGE_BYTES = 25L * 1024L * 1024L
        const val MIN_TRIM_STORAGE_BYTES = 50L * 1024L * 1024L
    }
}
