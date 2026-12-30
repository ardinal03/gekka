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
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.usecase.ExportCollageUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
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
 * Loads slot previews, manages pan/swap/layout/paper/preset state, and exports 2400px JPEGs.
 */
class CollageViewModel(
    initialSlotUri: MediaUri?,
    observePresets: ObservePresetsUseCase,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val exportCollageUseCase: ExportCollageUseCase,
    private val hasEnoughStorage: (Long) -> Boolean,
    private val loadLut: (String) -> CubeLutData?,
    private val loadSlotPreview: suspend (MediaUri) -> Bitmap?,
    private val loadThumbnail: suspend (MediaUri) -> Bitmap?,
    private val gradeBitmap: (Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap
) : ViewModel() {

    private val rawSlotCache = LinkedHashMap<String, Bitmap>()
    private val gradedSlotCache = LinkedHashMap<String, Bitmap>()
    private var activeGradedPresetId: String? = null
    private var gradeJob: Job? = null
    private val thumbnailRequests = mutableSetOf<String>()

    private val _uiState = MutableStateFlow(
        CollageUiState(
            spec = CollageSpec(
                slotUris = listOf(initialSlotUri?.takeIf { it.value.isNotBlank() }, null, null),
                slotOffsets = listOf(CollageSlotOffset.CENTER, CollageSlotOffset.CENTER, CollageSlotOffset.CENTER)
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
            val photos = withContext(Dispatchers.IO) {
                listGalleryPhotos(40).filter { !it.isVideo }
            }
            _uiState.update { it.copy(recentPhotos = photos) }
            photos.take(12).forEach { ensureThumbnailLoaded(it.uri) }
        }
        initialSlotUri?.takeIf { it.value.isNotBlank() }?.let { uri ->
            loadBitmapForSlot(0, uri)
        }
    }

    fun selectTab(tab: CollageToolTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectLayout(layout: CollageLayoutType) {
        _uiState.update { state ->
            val currentUris = state.spec.slotUris
            val currentOffsets = state.spec.slotOffsets
            val paddedUris = List(maxOf(3, layout.slotCount)) { idx -> currentUris.getOrNull(idx) }
            val paddedOffsets = List(maxOf(3, layout.slotCount)) { idx ->
                currentOffsets.getOrNull(idx) ?: CollageSlotOffset.CENTER
            }
            state.copy(
                spec = state.spec.copy(
                    layout = layout,
                    slotUris = paddedUris,
                    slotOffsets = paddedOffsets
                )
            )
        }
        rebuildDisplayBitmaps()
    }

    fun selectAspectRatio(ratio: CollageAspectRatio) {
        _uiState.update { it.copy(spec = it.spec.copy(aspectRatio = ratio)) }
    }

    fun selectPaper(paper: CollagePaperStyle) {
        _uiState.update { it.copy(spec = it.spec.copy(paper = paper)) }
    }

    fun selectSpacing(spacing: CollageSpacing) {
        _uiState.update { it.copy(spec = it.spec.copy(spacing = spacing)) }
    }

    fun toggleFooterStamp() {
        _uiState.update { state ->
            state.copy(spec = state.spec.copy(showFooterStamp = !state.spec.showFooterStamp))
        }
    }

    fun openSlotPicker(slotIndex: Int) {
        if (slotIndex !in 0 until _uiState.value.spec.layout.slotCount) return
        _uiState.update { it.copy(activePickerSlotIndex = slotIndex) }
        _uiState.value.recentPhotos.take(18).forEach { ensureThumbnailLoaded(it.uri) }
    }

    fun dismissSlotPicker() {
        _uiState.update { it.copy(activePickerSlotIndex = null) }
    }

    fun assignPhotoToSlot(slotIndex: Int, uri: MediaUri) {
        if (slotIndex !in 0 until _uiState.value.spec.layout.slotCount) return
        _uiState.update { state ->
            val uris = state.spec.slotUris.toMutableList()
            val offsets = state.spec.slotOffsets.toMutableList()
            while (uris.size <= slotIndex) uris.add(null)
            while (offsets.size <= slotIndex) offsets.add(CollageSlotOffset.CENTER)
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
            val uris = state.spec.slotUris.toMutableList()
            val offsets = state.spec.slotOffsets.toMutableList()
            while (uris.size < count) uris.add(null)
            while (offsets.size < count) offsets.add(CollageSlotOffset.CENTER)
            val tmpUri = uris[firstIndex]
            uris[firstIndex] = uris[secondIndex]
            uris[secondIndex] = tmpUri
            val tmpOff = offsets[firstIndex]
            offsets[firstIndex] = offsets[secondIndex]
            offsets[secondIndex] = tmpOff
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
            val offsets = state.spec.slotOffsets.toMutableList()
            while (offsets.size <= slotIndex) offsets.add(CollageSlotOffset.CENTER)
            val cur = offsets[slotIndex]
            offsets[slotIndex] = CollageSlotOffset(
                offsetX = cur.offsetX + deltaNormX,
                offsetY = cur.offsetY + deltaNormY
            ).clamped()
            state.copy(spec = state.spec.copy(slotOffsets = offsets))
        }
    }

    fun resetSlotOffset(slotIndex: Int) {
        _uiState.update { state ->
            if (slotIndex !in 0 until state.spec.layout.slotCount) return@update state
            val offsets = state.spec.slotOffsets.toMutableList()
            while (offsets.size <= slotIndex) offsets.add(CollageSlotOffset.CENTER)
            offsets[slotIndex] = CollageSlotOffset.CENTER
            state.copy(
                spec = state.spec.copy(slotOffsets = offsets),
                activePickerSlotIndex = null
            )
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
            val thumb = withContext(Dispatchers.IO) { loadThumbnail(uri) }
            if (thumb != null) {
                _uiState.update { state ->
                    state.copy(recentThumbnails = state.recentThumbnails + (key to thumb))
                }
            }
        }
    }

    fun exportCollage() {
        val state = _uiState.value
        if (state.isExporting || !state.spec.isReadyToExport) return
        if (!hasEnoughStorage(MIN_EXPORT_BYTES)) {
            emitFeedback(CollageFeedback.INSUFFICIENT_STORAGE)
            return
        }
        _uiState.update { it.copy(isExporting = true) }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { exportCollageUseCase(state.spec) }
            if (saved != null) {
                _uiState.update { it.copy(isExporting = false, exportedUri = saved) }
            } else {
                _uiState.update { it.copy(isExporting = false) }
                emitFeedback(CollageFeedback.EXPORT_FAILED)
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    private fun emitFeedback(feedback: CollageFeedback) {
        _uiState.update { it.copy(feedback = feedback, feedbackId = it.feedbackId + 1L) }
    }

    private fun loadBitmapForSlot(slotIndex: Int, uri: MediaUri) {
        val key = uri.value
        if (rawSlotCache.containsKey(key)) {
            val activePreset = _uiState.value.spec.unifiedPresetId
            if (activePreset != null && !gradedSlotCache.containsKey(key)) {
                schedulePreviewGrading(activePreset)
            } else {
                rebuildDisplayBitmaps()
            }
            return
        }
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) { loadSlotPreview(uri) } ?: return@launch
            rawSlotCache[key] = decoded
            val activePreset = _uiState.value.spec.unifiedPresetId
            if (activePreset != null) {
                schedulePreviewGrading(activePreset)
            } else if (_uiState.value.spec.activeSlotUris.getOrNull(slotIndex)?.value == key) {
                rebuildDisplayBitmaps()
            } else {
                rebuildDisplayBitmaps()
            }
        }
    }

    private fun schedulePreviewGrading(presetId: String?) {
        gradeJob?.cancel()
        if (presetId == null) {
            activeGradedPresetId = null
            gradedSlotCache.clear()
            _uiState.update { it.copy(isGradingPreview = false) }
            rebuildDisplayBitmaps()
            return
        }
        val preset = _uiState.value.presets.firstOrNull { it.id == presetId } ?: return
        if (activeGradedPresetId != presetId) {
            gradedSlotCache.clear()
            activeGradedPresetId = presetId
        }
        val neededUris = _uiState.value.spec.activeSlotUris
            .mapNotNull { it?.value }
            .distinct()
            .filter { rawSlotCache.containsKey(it) && !gradedSlotCache.containsKey(it) }
        if (neededUris.isEmpty()) {
            rebuildDisplayBitmaps()
            return
        }
        _uiState.update { it.copy(isGradingPreview = true) }
        gradeJob = viewModelScope.launch {
            val grade = SliderMapper.resolveGrade(preset)
            val lutData = withContext(Dispatchers.IO) { preset.lutAssetPath?.let(loadLut) }
            val newlyGraded = withContext(Dispatchers.Default) {
                neededUris.mapNotNull { uriKey ->
                    val raw = rawSlotCache[uriKey] ?: return@mapNotNull null
                    if (raw.isRecycled) return@mapNotNull null
                    uriKey to gradeBitmap(raw, grade, lutData)
                }
            }
            if (_uiState.value.spec.unifiedPresetId == presetId) {
                newlyGraded.forEach { (k, bmp) -> gradedSlotCache[k] = bmp }
                _uiState.update { it.copy(isGradingPreview = false) }
                rebuildDisplayBitmaps()
            }
        }
    }

    private fun rebuildDisplayBitmaps() {
        val spec = _uiState.value.spec
        val useGraded = spec.unifiedPresetId != null && activeGradedPresetId == spec.unifiedPresetId
        val list = spec.activeSlotUris.map { uri ->
            val key = uri?.value ?: return@map null
            if (useGraded) gradedSlotCache[key] ?: rawSlotCache[key] else rawSlotCache[key]
        }
        _uiState.update { it.copy(displayBitmaps = list) }
    }

    companion object {
        private const val MIN_EXPORT_BYTES = 16L * 1024L * 1024L
    }
}
