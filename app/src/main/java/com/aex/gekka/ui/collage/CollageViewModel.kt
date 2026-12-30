package com.aex.gekka.ui.collage

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CollageAspectRatio
import com.aex.gekka.domain.model.CollageLayoutType
import com.aex.gekka.domain.model.CollagePaperStyle
import com.aex.gekka.domain.model.CollageSlotOffset
import com.aex.gekka.domain.model.CollageSpacing
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.usecase.ExportCollageUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Presentation ViewModel for Gekka's Editorial Collage Studio (Diptych & Triptych).
 * Supports seeding 1–3 photos (auto-selecting a 3-slot layout when 3 photos are shared),
 * live pan/swap/paper/preset editing, and 2400px JPEG export.
 */
class CollageViewModel(
    initialSlotUris: List<MediaUri>,
    observePresets: ObservePresetsUseCase,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val exportCollageUseCase: ExportCollageUseCase,
    private val hasEnoughStorage: (Long) -> Boolean,
    loadLut: (String) -> CubeLutData?,
    private val loadSlotPreview: suspend (MediaUri) -> Bitmap?,
    private val loadThumbnail: suspend (MediaUri) -> Bitmap?,
    gradeBitmap: (Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val previewCache = CollagePreviewCache(loadLut = loadLut, gradeBitmap = gradeBitmap)
    private var gradeJob: Job? = null
    private val thumbnailRequests = mutableSetOf<String>()

    private val validInitialUris = initialSlotUris.filter { it.value.isNotBlank() }.take(3)
    private val initialLayout = if (validInitialUris.size >= 3) {
        CollageLayoutType.EDITORIAL_HERO_THREE
    } else {
        CollageLayoutType.DIPTYCH_SIDE
    }

    private val _uiState = MutableStateFlow(
        CollageUiState(
            spec = CollageSpec(
                layout = initialLayout,
                slotUris = List(3) { idx -> validInitialUris.getOrNull(idx) },
                slotOffsets = List(3) { CollageSlotOffset.CENTER }
            )
        )
    )
    val uiState: StateFlow<CollageUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observePresets().collect { catalog ->
                _uiState.update { it.copy(presets = catalog) }
            }
        }
        viewModelScope.launch {
            val photos = withContext(ioDispatcher) {
                listGalleryPhotos(40).filter { !it.isVideo }
            }
            _uiState.update { it.copy(recentPhotos = photos) }
            photos.take(12).forEach { ensureThumbnailLoaded(it.uri) }
        }
        validInitialUris.forEachIndexed { idx, uri -> loadBitmapForSlot(idx, uri) }
    }

    fun selectTab(tab: CollageToolTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun selectLayout(layout: CollageLayoutType) {
        _uiState.update { state ->
            val count = maxOf(3, layout.slotCount)
            state.copy(
                spec = state.spec.copy(
                    layout = layout,
                    slotUris = List(count) { idx -> state.spec.slotUris.getOrNull(idx) },
                    slotOffsets = List(count) { idx ->
                        state.spec.slotOffsets.getOrNull(idx) ?: CollageSlotOffset.CENTER
                    }
                )
            )
        }
        rebuildDisplayBitmaps()
    }

    fun selectAspectRatio(ratio: CollageAspectRatio) =
        _uiState.update { it.copy(spec = it.spec.copy(aspectRatio = ratio)) }

    fun selectPaper(paper: CollagePaperStyle) =
        _uiState.update { it.copy(spec = it.spec.copy(paper = paper)) }

    fun selectSpacing(spacing: CollageSpacing) =
        _uiState.update { it.copy(spec = it.spec.copy(spacing = spacing)) }

    fun toggleFooterStamp() = _uiState.update {
        it.copy(spec = it.spec.copy(showFooterStamp = !it.spec.showFooterStamp))
    }

    fun openSlotPicker(slotIndex: Int) {
        if (slotIndex !in 0 until _uiState.value.spec.layout.slotCount) return
        _uiState.update { it.copy(activePickerSlotIndex = slotIndex) }
        _uiState.value.recentPhotos.take(18).forEach { ensureThumbnailLoaded(it.uri) }
    }

    fun dismissSlotPicker() = _uiState.update { it.copy(activePickerSlotIndex = null) }

    fun assignPhotoToSlot(slotIndex: Int, uri: MediaUri) {
        if (slotIndex !in 0 until _uiState.value.spec.layout.slotCount) return
        _uiState.update { state ->
            val uris = state.spec.slotUris.toMutableList().apply { while (size <= slotIndex) add(null) }
            val offsets = state.spec.slotOffsets.toMutableList().apply {
                while (size <= slotIndex) add(CollageSlotOffset.CENTER)
            }
            uris[slotIndex] = uri
            offsets[slotIndex] = CollageSlotOffset.CENTER
            state.copy(
                spec = state.spec.copy(slotUris = uris, slotOffsets = offsets),
                activePickerSlotIndex = null
            )
        }
        loadBitmapForSlot(slotIndex, uri)
    }

    fun swapSlots(firstIndex: Int, secondIndex: Int) {
        val count = _uiState.value.spec.layout.slotCount
        if (firstIndex !in 0 until count || secondIndex !in 0 until count || firstIndex == secondIndex) return
        _uiState.update { state ->
            val uris = state.spec.slotUris.toMutableList().apply { while (size < count) add(null) }
            val offsets = state.spec.slotOffsets.toMutableList().apply {
                while (size < count) add(CollageSlotOffset.CENTER)
            }
            uris[firstIndex] = uris[secondIndex].also { uris[secondIndex] = uris[firstIndex] }
            offsets[firstIndex] = offsets[secondIndex].also { offsets[secondIndex] = offsets[firstIndex] }
            state.copy(
                spec = state.spec.copy(slotUris = uris, slotOffsets = offsets),
                activePickerSlotIndex = null
            )
        }
        rebuildDisplayBitmaps()
    }

    fun updateSlotOffset(slotIndex: Int, deltaNormX: Float, deltaNormY: Float) {
        _uiState.update { state ->
            if (slotIndex !in 0 until state.spec.layout.slotCount) return@update state
            val offsets = state.spec.slotOffsets.toMutableList().apply {
                while (size <= slotIndex) add(CollageSlotOffset.CENTER)
            }
            val cur = offsets[slotIndex]
            offsets[slotIndex] = CollageSlotOffset(cur.offsetX + deltaNormX, cur.offsetY + deltaNormY).clamped()
            state.copy(spec = state.spec.copy(slotOffsets = offsets))
        }
    }

    fun resetSlotOffset(slotIndex: Int) {
        _uiState.update { state ->
            if (slotIndex !in 0 until state.spec.layout.slotCount) return@update state
            val offsets = state.spec.slotOffsets.toMutableList().apply {
                while (size <= slotIndex) add(CollageSlotOffset.CENTER)
            }
            offsets[slotIndex] = CollageSlotOffset.CENTER
            state.copy(spec = state.spec.copy(slotOffsets = offsets), activePickerSlotIndex = null)
        }
    }

    fun selectUnifiedPreset(presetId: String?) {
        val normalized = presetId?.takeIf { it != CameraPreset.ORIGINAL_ID }
        if (_uiState.value.spec.unifiedPresetId == normalized) return
        _uiState.update { it.copy(spec = it.spec.copy(unifiedPresetId = normalized)) }
        schedulePreviewGrading(normalized)
    }

    fun ensureThumbnailLoaded(uri: MediaUri) {
        val key = uri.value
        if (key.isBlank() || _uiState.value.recentThumbnails.containsKey(key)) return
        if (!thumbnailRequests.add(key)) return
        viewModelScope.launch {
            val thumb = withContext(ioDispatcher) { loadThumbnail(uri) } ?: return@launch
            _uiState.update { it.copy(recentThumbnails = it.recentThumbnails + (key to thumb)) }
        }
    }

    fun exportCollage() {
        val state = _uiState.value
        if (state.isExporting || !state.spec.isReadyToExport) return
        if (!hasEnoughStorage(MIN_EXPORT_BYTES)) {
            _uiState.update { it.copy(feedback = CollageFeedback.INSUFFICIENT_STORAGE, feedbackId = it.feedbackId + 1L) }
            return
        }
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            val saved = withContext(ioDispatcher) { exportCollageUseCase(state.spec) }
            if (saved != null) {
                _uiState.update { it.copy(isExporting = false, exportedUri = saved) }
            } else {
                _uiState.update {
                    it.copy(isExporting = false, feedback = CollageFeedback.EXPORT_FAILED, feedbackId = it.feedbackId + 1L)
                }
            }
        }
    }

    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    private fun loadBitmapForSlot(slotIndex: Int, uri: MediaUri) {
        val key = uri.value
        if (previewCache.hasRaw(key)) {
            val activePreset = _uiState.value.spec.unifiedPresetId
            if (activePreset != null && !previewCache.hasGraded(key)) {
                schedulePreviewGrading(activePreset)
            } else {
                rebuildDisplayBitmaps()
            }
            return
        }
        viewModelScope.launch {
            val decoded = withContext(ioDispatcher) { loadSlotPreview(uri) } ?: return@launch
            previewCache.putRaw(key, decoded)
            val activePreset = _uiState.value.spec.unifiedPresetId
            if (activePreset != null) {
                schedulePreviewGrading(activePreset)
            } else if (_uiState.value.spec.activeSlotUris.getOrNull(slotIndex)?.value == key || true) {
                rebuildDisplayBitmaps()
            }
        }
    }

    private fun schedulePreviewGrading(presetId: String?) {
        gradeJob?.cancel()
        if (presetId == null) {
            previewCache.clearGraded()
            _uiState.update { it.copy(isGradingPreview = false) }
            rebuildDisplayBitmaps()
            return
        }
        val preset = _uiState.value.presets.firstOrNull { it.id == presetId } ?: return
        val neededKeys = previewCache.ungradedKeysFor(_uiState.value.spec, presetId)
        if (neededKeys.isEmpty()) {
            rebuildDisplayBitmaps()
            return
        }
        _uiState.update { it.copy(isGradingPreview = true) }
        gradeJob = viewModelScope.launch {
            val newlyGraded = previewCache.gradeKeys(preset, neededKeys)
            if (_uiState.value.spec.unifiedPresetId == presetId) {
                previewCache.commitGraded(newlyGraded)
                _uiState.update { it.copy(isGradingPreview = false) }
                rebuildDisplayBitmaps()
            }
        }
    }

    private fun rebuildDisplayBitmaps() {
        _uiState.update { it.copy(displayBitmaps = previewCache.resolveDisplayBitmaps(it.spec)) }
    }

    companion object {
        private const val MIN_EXPORT_BYTES = 16L * 1024L * 1024L
    }
}
