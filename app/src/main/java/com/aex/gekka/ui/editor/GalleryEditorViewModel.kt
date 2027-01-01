package com.aex.gekka.ui.editor

import android.graphics.Bitmap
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
import com.aex.gekka.domain.preset.CubeLutData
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
import timber.log.Timber
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    @param:ApplicationScope private val teardownScope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val sourceUri: MediaUri = MediaUri(sourceUriValue)

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("sourceUri") sourceUri: String,
            initialThumbnail: Bitmap? = null,
            @Assisted("startInEditMode") startInEditMode: Boolean = false,
            @Assisted("initialSeedIsFullPreview") initialSeedIsFullPreview: Boolean = false
        ): GalleryEditorViewModel
    }

    private var previewRenderJob: Job? = null
    private var previewRenderDirty: Boolean = false
    private var photoLoadJob: Job? = null
    private var galleryLoadJob: Job? = null
    private var carouselPreloadJob: Job? = null
    private var presetThumbJob: Job? = null
    private var presetThumbSeedSource: Bitmap? = null
    private var isDeletingPhoto: Boolean = false
    private var sourceDateTakenMs: Long? = null
    private var activeLutCache: Pair<String?, CubeLutData?> = null to null
    private val feedbackSeq = AtomicLong(0L)
    private var nextExternalId: Long = -1L
    private val inFlightPreviews = mutableSetOf<String>()
    private val inFlightThumbnails = mutableSetOf<String>()
    private val undoStack = ArrayDeque<EditSnapshot>()
    private val redoStack = ArrayDeque<EditSnapshot>()
    private var lastTweakSnapshotMs: Long = 0L

    private data class EditSnapshot(
        val preset: CameraPreset,
        val activeTab: PresetTab,
        val tweak: SimpleTweak,
        val opticalFx: OpticalFxState,
        val signatureFrame: SignatureFrameConfig,
        val cropTransform: PhotoCropTransform,
        val hasAppliedEdit: Boolean,
        val hasCustomizedOpticalFx: Boolean
    )

    private var galleryFocusSeq: Long = 0L
    private var isSavingCustomPreset: Boolean = false

    private val _uiState = MutableStateFlow(
        buildInitialUiState(
            sourceUri = sourceUri,
            deviceIdentity = deviceIdentity,
            initialThumbnail = initialThumbnail
        )
    )
    val uiState: StateFlow<GalleryEditorUiState> = _uiState.asStateFlow()

    private fun buildInitialUiState(
        sourceUri: MediaUri,
        deviceIdentity: DeviceIdentity,
        initialThumbnail: Bitmap?
    ): GalleryEditorUiState {
        val validThumb = initialThumbnail?.takeUnless { it.isRecycled }
        if (startInEditMode) {
            return GalleryEditorUiState(
                sourceUri = sourceUri,
                deviceIdentity = deviceIdentity,
                isEditing = true,
                isLoadingGallery = false,
                originalBitmap = validThumb,
                gradedBitmap = validThumb,
                isLoadingPhoto = validThumb == null,
                opticalFx = OpticalFxState.OFF
            )
        }
        if (validThumb == null || sourceUri.value.isBlank()) {
            return GalleryEditorUiState(sourceUri = sourceUri, deviceIdentity = deviceIdentity)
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
            galleryPhotos = persistentListOf(seedItem),
            currentPhotoIndex = 0,
            isLoadingGallery = false,
            thumbnailBitmaps = persistentMapOf(sourceUri.value to validThumb)
        )
    }

    init {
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
                val resolvedActive = if (currentActive.isOriginal) {
                    CameraPreset.ORIGINAL
                } else {
                    presetList.firstOrNull { it.id == currentActive.id } ?: CameraPreset.ORIGINAL
                }
                _uiState.update { state ->
                    val nextTab = if (state.activePresetTab == PresetTab.CUSTOM &&
                        PresetTab.CUSTOM !in PresetTab.visibleTabs(presetList)
                    ) {
                        PresetTab.DAILY_PICKS
                    } else {
                        state.activePresetTab
                    }
                    state.copy(
                        presets = presetList.toImmutableList(),
                        activePreset = resolvedActive,
                        activePresetTab = nextTab
                    )
                }
            }
        }

        if (startInEditMode) {
            if (initialSeedIsFullPreview && _uiState.value.originalBitmap != null) {
                viewModelScope.launch {
                    sourceDateTakenMs = galleryPreviewFacade.loadPhotoDateTakenMs(sourceUri)
                }
                generateEditorPresetThumbnailsForActiveTab()
            } else {
                loadPhotoInternal(sourceUri)
            }
        } else {
            if (sourceUri.value.isNotBlank()) {
                preloadInitialSeedPreview(sourceUri)
            }
            loadGalleryCarousel(focusUri = sourceUri)
        }
    }

    private fun preloadInitialSeedPreview(uri: MediaUri) {
        val key = uri.value
        if (_uiState.value.previewBitmaps.containsKey(key) || !inFlightPreviews.add(key)) return
        viewModelScope.launch {
            try {
                val decoded = galleryPreviewFacade.loadOriginalPreview(uri)
                if (decoded != null) {
                    _uiState.update { st ->
                        val updatedMap = (st.previewBitmaps + (key to decoded)).toImmutableMap()
                        val isCurrent = st.sourceUri == uri
                        st.copy(
                            previewBitmaps = updatedMap,
                            originalBitmap = if (isCurrent) decoded else st.originalBitmap,
                            gradedBitmap = if (isCurrent && !st.hasAppliedEdit) decoded else st.gradedBitmap,
                            isLoadingPhoto = if (isCurrent) false else st.isLoadingPhoto,
                            loadFailed = if (isCurrent) false else st.loadFailed
                        )
                    }
                }
            } finally {
                inFlightPreviews.remove(key)
            }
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

    private var hasCustomizedOpticalFx: Boolean = false

    fun emitFeedback(feedback: EditorFeedback) {
        _uiState.update { it.copy(feedback = feedback, feedbackId = feedbackSeq.incrementAndGet()) }
    }

    private fun loadGalleryCarousel(focusUri: MediaUri) {
        galleryLoadJob?.cancel()
        galleryLoadJob = viewModelScope.launch {
            val gekkaPhotos = withContext(ioDispatcher) {
                runSuspendCatching { listGalleryPhotos(limit = MAX_GALLERY_ITEMS) }.getOrDefault(emptyList())
            }
            val existingIdx = gekkaPhotos.indexOfFirst { it.uri == focusUri }
            val resolvedList: List<GalleryPhotoItem>
            val resolvedIndex: Int
            if (existingIdx >= 0) {
                resolvedList = gekkaPhotos
                resolvedIndex = existingIdx
            } else if (focusUri.value.isBlank()) {
                resolvedList = gekkaPhotos
                resolvedIndex = 0
            } else {
                val dateMs = galleryPreviewFacade.loadPhotoDateTakenMs(focusUri) ?: System.currentTimeMillis()
                val meta = withContext(ioDispatcher) { contentUriResolver.resolveExternalMediaInfo(focusUri.value) }
                val externalItem = GalleryPhotoItem(
                    id = nextExternalId--,
                    uri = focusUri,
                    displayName = contentUriResolver.resolveDisplayName(focusUri.value).orEmpty(),
                    dateTakenMs = dateMs,
                    width = meta?.width ?: 0,
                    height = meta?.height ?: 0,
                    isVideo = meta?.isVideo == true,
                    durationMs = meta?.durationMs ?: 0L
                )
                resolvedList = listOf(externalItem) + gekkaPhotos
                resolvedIndex = 0
            }

            val activeItem = resolvedList.getOrNull(resolvedIndex)
            _uiState.update { state ->
                state.copy(
                    galleryPhotos = resolvedList.toImmutableList(),
                    currentPhotoIndex = resolvedIndex,
                    galleryFocusEpoch = ++galleryFocusSeq,
                    sourceUri = activeItem?.uri ?: focusUri,
                    isLoadingGallery = false
                )
            }
            if (activeItem != null) {
                sourceDateTakenMs = activeItem.dateTakenMs
                preloadCarouselWindow(resolvedIndex)
            }
        }
    }

    fun onGalleryPageSelected(index: Int) {
        val state = _uiState.value
        val item = state.galleryPhotos.getOrNull(index) ?: return
        if (index == state.currentPhotoIndex && state.sourceUri == item.uri) return

        val cached = state.previewBitmaps[item.uri.value]
        val hasAnyFrame = cached != null || state.thumbnailBitmaps.containsKey(item.uri.value)
        sourceDateTakenMs = item.dateTakenMs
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
        preloadCarouselWindow(index, debounceMs = if (hasAnyFrame) 55L else 0L)
    }

    fun ensureThumbnailLoaded(uri: MediaUri) {
        val key = uri.value
        if (_uiState.value.thumbnailBitmaps.containsKey(key) || !inFlightThumbnails.add(key)) return
        viewModelScope.launch {
            try {
                val thumb = withContext(ioDispatcher) { galleryPreviewFacade.loadThumbnail(uri) }
                if (thumb != null) {
                    _uiState.update { state ->
                        if (state.thumbnailBitmaps.containsKey(key)) {
                            state
                        } else {
                            state.copy(thumbnailBitmaps = (state.thumbnailBitmaps + (key to thumb)).toImmutableMap())
                        }
                    }
                }
            } finally {
                inFlightThumbnails.remove(key)
            }
        }
    }

    fun enterEditMode() {
        val state = _uiState.value
        val activeItem = state.galleryPhotos.getOrNull(state.currentPhotoIndex)
        if (activeItem?.isVideo == true) return
        val uri = activeItem?.uri ?: state.sourceUri
        val cached = state.previewBitmaps[uri.value] ?: state.originalBitmap
        clearHistory()
        hasCustomizedOpticalFx = false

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
        cancelPreviewRender()
        clearHistory()
        hasCustomizedOpticalFx = false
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
        cancelPreviewRender()
        photoLoadJob?.cancel()
        presetThumbJob?.cancel()
        presetThumbSeedSource = null
        clearHistory()
        hasCustomizedOpticalFx = false

        val state = _uiState.value
        val existingIdx = state.galleryPhotos.indexOfFirst { it.uri == newUri }
        if (existingIdx >= 0) {
            val cached = state.previewBitmaps[newUri.value]
            sourceDateTakenMs = state.galleryPhotos[existingIdx].dateTakenMs
            _uiState.update {
                it.copy(
                    currentPhotoIndex = existingIdx,
                    galleryFocusEpoch = ++galleryFocusSeq,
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
                generateEditorPresetThumbnailsForActiveTab()
            }
            preloadCarouselWindow(existingIdx)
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
                    galleryFocusEpoch = ++galleryFocusSeq,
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
                preloadCarouselWindow(0)
            }
        }
    }

    private fun preloadCarouselWindow(centerIndex: Int, debounceMs: Long = 0L) {
        carouselPreloadJob?.cancel()
        carouselPreloadJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val photos = _uiState.value.galleryPhotos
            if (photos.isEmpty()) return@launch

            val keepUris = photos.mapIndexedNotNull { idx, item ->
                if (abs(idx - centerIndex) <= CACHE_EVICT_RADIUS) item.uri.value else null
            }.toSet()
            val keepThumbUris = photos.mapIndexedNotNull { idx, item ->
                if (abs(idx - centerIndex) <= THUMB_EVICT_RADIUS) item.uri.value else null
            }.toSet()

            // Trim far-away full previews & thumbnails to prevent unbounded RAM growth on large galleries
            _uiState.update { state ->
                val prunedPreviews = state.previewBitmaps.filterKeys { it in keepUris }.toImmutableMap()
                val prunedThumbs = state.thumbnailBitmaps.filterKeys { it in keepThumbUris }.toImmutableMap()
                if (prunedPreviews.size == state.previewBitmaps.size &&
                    prunedThumbs.size == state.thumbnailBitmaps.size
                ) {
                    state
                } else {
                    state.copy(previewBitmaps = prunedPreviews, thumbnailBitmaps = prunedThumbs)
                }
            }

            val offsets = listOf(0, 1, -1, 2, -2)
            for (delta in offsets) {
                val targetIdx = centerIndex + delta
                val item = photos.getOrNull(targetIdx) ?: continue
                val key = item.uri.value
                if (_uiState.value.previewBitmaps.containsKey(key)) {
                    if (delta == 0) {
                        val bmp = _uiState.value.previewBitmaps[key]
                        _uiState.update { st ->
                            if (st.sourceUri == item.uri && st.originalBitmap == null) {
                                st.copy(
                                    originalBitmap = bmp,
                                    gradedBitmap = bmp,
                                    isLoadingPhoto = false,
                                    loadFailed = false
                                )
                            } else {
                                st
                            }
                        }
                    }
                    continue
                }
                if (!inFlightPreviews.add(key)) continue
                try {
                    val decoded = galleryPreviewFacade.loadOriginalPreview(item.uri)
                    if (decoded != null) {
                        _uiState.update { st ->
                            val updatedMap = (st.previewBitmaps + (key to decoded)).toImmutableMap()
                            val isCurrent = st.sourceUri == item.uri
                            st.copy(
                                previewBitmaps = updatedMap,
                                failedPreviewUris = (st.failedPreviewUris - key).toImmutableSet(),
                                originalBitmap = if (isCurrent) decoded else st.originalBitmap,
                                gradedBitmap = if (isCurrent && !st.hasAppliedEdit) decoded else st.gradedBitmap,
                                isLoadingPhoto = if (isCurrent) false else st.isLoadingPhoto,
                                loadFailed = if (isCurrent) false else st.loadFailed
                            )
                        }
                    } else {
                        _uiState.update { st ->
                            val isCurrent = st.sourceUri == item.uri
                            st.copy(
                                failedPreviewUris = (st.failedPreviewUris + key).toImmutableSet(),
                                isLoadingPhoto = if (isCurrent) false else st.isLoadingPhoto,
                                loadFailed = if (isCurrent) true else st.loadFailed
                            )
                        }
                    }
                } finally {
                    inFlightPreviews.remove(key)
                }
            }
        }
    }

    private fun loadPhotoInternal(uri: MediaUri) {
        photoLoadJob?.cancel()
        photoLoadJob = viewModelScope.launch {
            val loaded = galleryPreviewFacade.loadOriginalPreview(uri)
            val dateTaken = galleryPreviewFacade.loadPhotoDateTakenMs(uri)
            if (_uiState.value.sourceUri != uri) return@launch
            sourceDateTakenMs = dateTaken
            if (loaded == null) {
                _uiState.update {
                    it.copy(
                        isLoadingPhoto = false,
                        loadFailed = true,
                        hasAppliedEdit = false
                    )
                }
            } else {
                var needsRerender = false
                _uiState.update { current ->
                    needsRerender = current.hasAppliedEdit
                    current.copy(
                        previewBitmaps = (current.previewBitmaps + (uri.value to loaded)).toImmutableMap(),
                        originalBitmap = loaded,
                        gradedBitmap = if (current.hasAppliedEdit) current.gradedBitmap else loaded,
                        isLoadingPhoto = false,
                        loadFailed = false
                    )
                }
                if (needsRerender) {
                    schedulePreviewRender(debounceMs = 0L)
                }
                if (_uiState.value.isEditing) {
                    generateEditorPresetThumbnailsForActiveTab()
                }
            }
        }
    }

    fun selectPresetTab(tab: PresetTab) {
        _uiState.update { it.copy(activePresetTab = tab) }
        if (_uiState.value.isEditing) {
            generateEditorPresetThumbnailsForActiveTab()
        }
    }

    private fun generateEditorPresetThumbnailsForActiveTab() {
        val state = _uiState.value
        val source = state.originalBitmap?.takeIf { !it.isRecycled } ?: return
        val existingCache = if (presetThumbSeedSource === source) {
            state.presetThumbnails
        } else {
            presetThumbSeedSource = source
            _uiState.update { it.copy(presetThumbnails = persistentMapOf()) }
            emptyMap()
        }
        val tabPresets = listOf(CameraPreset.ORIGINAL) + state.activePresetTab.filterPresets(state.presets)
        val remainingPresets = state.presets.filter { p -> tabPresets.none { it.id == p.id } }
        val firstBatch = tabPresets.filter { it.id !in existingCache }
        val secondBatch = remainingPresets.filter { it.id !in existingCache }
        if (firstBatch.isEmpty() && secondBatch.isEmpty()) return

        presetThumbJob?.cancel()
        presetThumbJob = viewModelScope.launch {
            if (firstBatch.isNotEmpty()) {
                val renderedFirst = runSuspendCatching {
                    galleryPreviewFacade.renderEditorPresetThumbnails(source, firstBatch)
                }.getOrDefault(emptyMap())
                if (renderedFirst.isNotEmpty() && presetThumbSeedSource === source) {
                    _uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedFirst).toImmutableMap())
                    }
                }
            }
            if (secondBatch.isNotEmpty() && presetThumbSeedSource === source) {
                val renderedRest = runSuspendCatching {
                    galleryPreviewFacade.renderEditorPresetThumbnails(source, secondBatch)
                }.getOrDefault(emptyMap())
                if (renderedRest.isNotEmpty() && presetThumbSeedSource === source) {
                    _uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedRest).toImmutableMap())
                    }
                }
            }
        }
    }

    fun selectPreset(preset: CameraPreset) {
        val current = _uiState.value
        if (preset.isOriginal) {
            if (current.activePreset.isOriginal) return
            pushUndoSnapshot()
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
            _uiState.update { state ->
                state.copy(
                    activePreset = CameraPreset.ORIGINAL,
                    tweak = nextTweak,
                    opticalFx = nextFx,
                    hasAppliedEdit = stillHasEdits,
                    gradedBitmap = if (stillHasEdits) state.gradedBitmap else state.originalBitmap,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = false
                )
            }
            if (stillHasEdits) {
                schedulePreviewRender(debounceMs = 0L)
            } else {
                cancelPreviewRender()
            }
            return
        }
        pushUndoSnapshot()
        var tabChanged = false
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
            it.copy(
                activePreset = preset,
                activePresetTab = resolvedTab,
                tweak = preservedTweak,
                opticalFx = resolvedFx,
                hasAppliedEdit = true,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (tabChanged && _uiState.value.isEditing) {
            generateEditorPresetThumbnailsForActiveTab()
        }
        schedulePreviewRender(debounceMs = 0L)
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
        opticalFx.grain != com.aex.gekka.domain.model.GrainLevel.OFF ||
        opticalFx.glowEnabled ||
        opticalFx.dateStampEnabled ||
        signatureFrame.enabled

    fun cycleGrainLevel() {
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun toggleGlow() {
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun toggleDateStamp() {
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun toggleFavorite(presetId: String) {
        viewModelScope.launch(ioDispatcher) { toggleFavoritePreset(presetId) }
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        val currentState = _uiState.value
        val candidateTweak = transform(currentState.tweak).clamped()
        if (candidateTweak == currentState.tweak) return
        val now = System.currentTimeMillis()
        if (now - lastTweakSnapshotMs > TWEAK_HISTORY_WINDOW_MS) {
            pushUndoSnapshot()
        }
        lastTweakSnapshotMs = now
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun resetTweak() {
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun setSignatureFrame(enabled: Boolean, style: SignatureFrameStyle) {
        val current = _uiState.value.signatureFrame
        val next = current.copy(enabled = enabled, style = style)
        if (next == current) return
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) schedulePreviewRender(debounceMs = 0L) else cancelPreviewRender()
    }

    fun setCropAspect(aspect: EditorCropAspect) {
        val current = _uiState.value.cropTransform
        if (current.aspect == aspect) return
        pushUndoSnapshot()
        applyCropUpdate(current.copy(aspect = aspect).normalized(), debounceMs = 0L)
    }

    fun rotatePhotoClockwise() {
        val current = _uiState.value.cropTransform
        pushUndoSnapshot()
        applyCropUpdate(current.rotatedClockwise().normalized(), debounceMs = 0L)
    }

    fun flipPhotoHorizontally() {
        val current = _uiState.value.cropTransform
        pushUndoSnapshot()
        applyCropUpdate(current.flippedHorizontally().normalized(), debounceMs = 0L)
    }

    fun setStraightenDegrees(degrees: Float) {
        val current = _uiState.value.cropTransform
        val next = current.copy(straightenDegrees = degrees).normalized()
        if (next == current) return
        val now = System.currentTimeMillis()
        if (now - lastTweakSnapshotMs > TWEAK_HISTORY_WINDOW_MS) {
            pushUndoSnapshot()
        }
        lastTweakSnapshotMs = now
        applyCropUpdate(next, debounceMs = 0L)
    }

    fun resetCropTransform() {
        val current = _uiState.value.cropTransform
        if (current.isIdentity) return
        pushUndoSnapshot()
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        if (stillHasEdits) {
            schedulePreviewRender(debounceMs = debounceMs)
        } else {
            cancelPreviewRender()
        }
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(captureSnapshot(_uiState.value))
        applySnapshot(previous)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(captureSnapshot(_uiState.value))
        applySnapshot(next)
    }

    fun revertAllEdits() {
        val state = _uiState.value
        if (!state.hasAppliedEdit) return
        pushUndoSnapshot()
        hasCustomizedOpticalFx = false
        cancelPreviewRender()
        lastTweakSnapshotMs = 0L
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
                canUndo = undoStack.isNotEmpty(),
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

    private fun pushUndoSnapshot() {
        val snap = captureSnapshot(_uiState.value)
        if (undoStack.size >= MAX_HISTORY_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snap)
        redoStack.clear()
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        lastTweakSnapshotMs = 0L
    }

    private fun applySnapshot(snapshot: EditSnapshot) {
        lastTweakSnapshotMs = 0L
        hasCustomizedOpticalFx = snapshot.hasCustomizedOpticalFx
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
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        if (_uiState.value.isEditing) {
            generateEditorPresetThumbnailsForActiveTab()
        }
        if (snapshot.hasAppliedEdit) {
            schedulePreviewRender(debounceMs = 0L)
        } else {
            cancelPreviewRender()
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
                _uiState.update { st ->
                    st.copy(
                        galleryPhotos = updatedList.toImmutableList(),
                        currentPhotoIndex = nextIndex,
                        galleryFocusEpoch = ++galleryFocusSeq,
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
                preloadCarouselWindow(nextIndex)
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
                pushUndoSnapshot()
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
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = false,
                        isSavePresetDialogOpen = false,
                        isTweakSheetOpen = false,
                        feedback = EditorFeedback.PresetSaved(saved.name),
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                generateEditorPresetThumbnailsForActiveTab()
                schedulePreviewRender(debounceMs = 0L)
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
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        activePreset = imported,
                        activePresetTab = PresetTab.CUSTOM,
                        tweak = SimpleTweak.DEFAULT,
                        opticalFx = imported.defaultOpticalFx,
                        hasAppliedEdit = true,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = false,
                        feedback = EditorFeedback.LutImported(imported.name),
                        feedbackId = feedbackSeq.incrementAndGet()
                    )
                }
                schedulePreviewRender(debounceMs = 0L)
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
                runSuspendCatching { listGalleryPhotos(limit = MAX_GALLERY_ITEMS) }.getOrDefault(emptyList())
            }
            if (refreshed.isEmpty()) return@launch
            val currentUri = _uiState.value.sourceUri
            val newIndex = refreshed.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
            _uiState.update { it.copy(galleryPhotos = refreshed.toImmutableList(), currentPhotoIndex = newIndex) }
        }
    }

    override fun onCleared() {
        cancelPreviewRender()
        photoLoadJob?.cancel()
        galleryLoadJob?.cancel()
        carouselPreloadJob?.cancel()
        _uiState.update {
            it.copy(
                gradedBitmap = null,
                originalBitmap = null,
                previewBitmaps = persistentMapOf(),
                thumbnailBitmaps = persistentMapOf()
            )
        }
    }

    private fun cancelPreviewRender() {
        previewRenderDirty = false
        previewRenderJob?.cancel()
        previewRenderJob = null
    }

    /**
     * Conflated latest-state render pump: renders immediately on the first change and marks
     * [previewRenderDirty] while a GPU frame is in flight instead of cancelling and starving at
     * 120Hz/240Hz touch sampling rates.
     */
    private fun schedulePreviewRender(debounceMs: Long) {
        previewRenderDirty = true
        if (previewRenderJob?.isActive == true) return
        previewRenderJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            while (previewRenderDirty) {
                previewRenderDirty = false
                val state = _uiState.value
                val original = state.originalBitmap ?: return@launch
                if (!state.hasAppliedEdit) return@launch
                val grade = resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
                val lutPath = state.activePreset.lutAssetPath
                val lutData = if (lutPath == activeLutCache.first) {
                    activeLutCache.second
                } else {
                    withContext(ioDispatcher) { lutPath?.let { galleryPreviewFacade.loadLut(it) } }.also {
                        activeLutCache = lutPath to it
                    }
                }
                val dateStampText = if (state.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format(sourceDateTakenMs ?: System.currentTimeMillis())
                } else {
                    null
                }

                val nextGraded = galleryPreviewFacade.renderPreview(
                    original,
                    grade,
                    lutData,
                    state.signatureFrame,
                    deviceIdentity.marketingName,
                    state.activePreset.name,
                    dateStampText,
                    state.cropTransform
                ) ?: continue

                if (_uiState.value.originalBitmap === original && _uiState.value.hasAppliedEdit) {
                    _uiState.update { it.copy(gradedBitmap = nextGraded) }
                }
            }
        }
    }

    private companion object {
        private const val MAX_GALLERY_ITEMS = 100
        private const val CACHE_EVICT_RADIUS = 6
        private const val THUMB_EVICT_RADIUS = 20
        private const val MAX_HISTORY_SIZE = 30
        private const val TWEAK_HISTORY_WINDOW_MS = 600L
        private const val MIN_EXPORT_STORAGE_BYTES = 25L * 1024L * 1024L
        private const val MIN_TRIM_STORAGE_BYTES = 50L * 1024L * 1024L
    }
}
