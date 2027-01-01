package com.aex.gekka.ui.editor

import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Manages gallery MediaStore listing, sliding-window preview/thumbnail preloading,
 * and OOM-safe cache eviction for [GalleryEditorViewModel].
 */
internal class GalleryCarouselLoader(
    private val uiState: MutableStateFlow<GalleryEditorUiState>,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    private val contentUriResolver: ContentUriResolver,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope
) {

    private var photoLoadJob: Job? = null
    private var galleryLoadJob: Job? = null
    private var carouselPreloadJob: Job? = null
    private var nextExternalId: Long = -1L
    private var galleryFocusSeq: Long = 0L

    fun nextFocusEpoch(): Long = ++galleryFocusSeq
    private val inFlightPreviews = mutableSetOf<String>()
    private val inFlightThumbnails = mutableSetOf<String>()

    fun preloadInitialSeedPreview(uri: MediaUri) {
        val key = uri.value
        if (uiState.value.previewBitmaps.containsKey(key) || !inFlightPreviews.add(key)) return
        viewModelScope.launch {
            try {
                val decoded = galleryPreviewFacade.loadOriginalPreview(uri)
                if (decoded != null) {
                    uiState.update { st ->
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

    fun loadGalleryCarousel(
        focusUri: MediaUri,
        onSourceDateTakenUpdated: (Long?) -> Unit
    ) {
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
            uiState.update { state ->
                state.copy(
                    galleryPhotos = resolvedList.toImmutableList(),
                    currentPhotoIndex = resolvedIndex,
                    galleryFocusEpoch = ++galleryFocusSeq,
                    sourceUri = activeItem?.uri ?: focusUri,
                    isLoadingGallery = false
                )
            }
            if (activeItem != null) {
                onSourceDateTakenUpdated(activeItem.dateTakenMs)
                preloadCarouselWindow(resolvedIndex)
            }
        }
    }

    fun ensureThumbnailLoaded(uri: MediaUri) {
        val key = uri.value
        if (uiState.value.thumbnailBitmaps.containsKey(key) || !inFlightThumbnails.add(key)) return
        viewModelScope.launch {
            try {
                val thumb = withContext(ioDispatcher) { galleryPreviewFacade.loadThumbnail(uri) }
                if (thumb != null) {
                    uiState.update { state ->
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

    fun preloadCarouselWindow(centerIndex: Int, debounceMs: Long = 0L) {
        carouselPreloadJob?.cancel()
        carouselPreloadJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val photos = uiState.value.galleryPhotos
            if (photos.isEmpty()) return@launch

            val keepUris = photos.mapIndexedNotNull { idx, item ->
                if (abs(idx - centerIndex) <= CACHE_EVICT_RADIUS) item.uri.value else null
            }.toSet()
            val keepThumbUris = photos.mapIndexedNotNull { idx, item ->
                if (abs(idx - centerIndex) <= THUMB_EVICT_RADIUS) item.uri.value else null
            }.toSet()

            uiState.update { state ->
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
                if (uiState.value.previewBitmaps.containsKey(key)) {
                    if (delta == 0) {
                        val bmp = uiState.value.previewBitmaps[key]
                        uiState.update { st ->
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
                        uiState.update { st ->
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
                        uiState.update { st ->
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

    fun loadPhotoInternal(
        uri: MediaUri,
        onSourceDateTakenUpdated: (Long?) -> Unit,
        onNeedsRerender: () -> Unit,
        onReadyForThumbnails: () -> Unit
    ) {
        photoLoadJob?.cancel()
        photoLoadJob = viewModelScope.launch {
            val loaded = galleryPreviewFacade.loadOriginalPreview(uri)
            val dateTaken = galleryPreviewFacade.loadPhotoDateTakenMs(uri)
            if (uiState.value.sourceUri != uri) return@launch
            onSourceDateTakenUpdated(dateTaken)
            if (loaded == null) {
                uiState.update {
                    it.copy(
                        isLoadingPhoto = false,
                        loadFailed = true,
                        hasAppliedEdit = false
                    )
                }
            } else {
                var needsRerender = false
                uiState.update { current ->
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
                    onNeedsRerender()
                }
                if (uiState.value.isEditing) {
                    onReadyForThumbnails()
                }
            }
        }
    }

    fun cancelAll() {
        photoLoadJob?.cancel()
        galleryLoadJob?.cancel()
        carouselPreloadJob?.cancel()
    }

    internal companion object {
        const val MAX_GALLERY_ITEMS = 100
        private const val CACHE_EVICT_RADIUS = 6
        private const val THUMB_EVICT_RADIUS = 20
    }
}
