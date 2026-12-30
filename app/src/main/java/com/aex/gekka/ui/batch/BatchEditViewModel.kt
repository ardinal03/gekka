package com.aex.gekka.ui.batch

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.usecase.BatchExportPhotosUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ViewModel for Gekka's Batch Preset Studio (`v3.6-C`):
 * Manages up to 20 photos, live WYSIWYG preview of any selected thumbnail, unified preset/FX/frame
 * controls, and memory-safe serial background export with live progress & cancel support.
 */
class BatchEditViewModel(
    initialUris: List<MediaUri>,
    initialTruncatedCount: Int = 0,
    private val deviceIdentity: DeviceIdentity,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val listGalleryPhotos: ListGalleryPhotosUseCase,
    private val batchExportPhotos: BatchExportPhotosUseCase,
    private val hasEnoughStorage: (Long) -> Boolean,
    private val loadLut: (String) -> CubeLutData?,
    private val loadOriginalPreview: suspend (MediaUri) -> Bitmap?,
    private val loadThumbnail: suspend (MediaUri) -> Bitmap?,
    private val loadPhotoDateTakenMs: suspend (MediaUri) -> Long?,
    private val renderPreview: suspend (
        Bitmap,
        ResolvedShaderGrade,
        CubeLutData?,
        SignatureFrameConfig,
        String,
        String,
        String?,
        PhotoCropTransform
    ) -> Bitmap?,
    private val renderPresetThumbnails: suspend (Bitmap, List<CameraPreset>) -> Map<String, Bitmap> = { _, _ -> emptyMap() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BatchEditUiState(
            photoUris = initialUris.distinct().take(GekkaConstants.Storage.MAX_BATCH_PHOTOS),
            truncatedShareCount = initialTruncatedCount,
            feedback = if (initialTruncatedCount > 0) BatchFeedback.TRUNCATED_SHARE else null
        )
    )
    val uiState: StateFlow<BatchEditUiState> = _uiState.asStateFlow()

    private val previewOriginals = LinkedHashMap<MediaUri, Bitmap>(8, 0.75f, true)
    private val photoDateStampCache = mutableMapOf<MediaUri, String>()
    private val exportCancelled = AtomicBoolean(false)
    private var isExportingSync = false
    private var renderJob: Job? = null
    private var thumbRenderJob: Job? = null
    private var lastPresetThumbUri: MediaUri? = null

    init {
        viewModelScope.launch {
            observePresets().collect { catalog ->
                _uiState.update { state ->
                    val synced = if (state.activePreset.isOriginal) {
                        CameraPreset.ORIGINAL
                    } else {
                        catalog.firstOrNull { it.id == state.activePreset.id } ?: state.activePreset
                    }
                    state.copy(presets = catalog, activePreset = synced)
                }
            }
        }
        viewModelScope.launch {
            val settings = observeAppSettings().first()
            val catalog = _uiState.value.presets
            val initialPreset = catalog.firstOrNull { it.id == settings.lastSelectedPresetId }
                ?: _uiState.value.activePreset
            _uiState.update {
                it.copy(
                    activePreset = initialPreset,
                    opticalFx = initialPreset.defaultOpticalFx,
                    signatureFrame = settings.signatureFrame
                )
            }
            if (_uiState.value.photoUris.isNotEmpty()) {
                loadThumbnailsFor(_uiState.value.photoUris)
                scheduleActivePreviewRender(debounceMs = 0L)
            }
            loadRecentGallery()
        }
    }

    fun selectPhoto(index: Int) {
        val uris = _uiState.value.photoUris
        if (index !in uris.indices || index == _uiState.value.selectedIndex) return
        _uiState.update { it.copy(selectedIndex = index) }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun addPhotos(uris: List<MediaUri>) {
        if (uris.isEmpty()) return
        val existing = _uiState.value.photoUris
        val merged = (existing + uris.filter { it.value.isNotBlank() }).distinct()
        val limited = merged.take(GekkaConstants.Storage.MAX_BATCH_PHOTOS)
        val hitLimit = merged.size > GekkaConstants.Storage.MAX_BATCH_PHOTOS
        val wasEmpty = existing.isEmpty()
        val newlyAdded = limited.filter { it !in existing }
        _uiState.update { state ->
            state.copy(
                photoUris = limited,
                selectedIndex = if (wasEmpty) 0 else state.selectedIndex.coerceIn(0, (limited.size - 1).coerceAtLeast(0)),
                isAddPickerOpen = false,
                feedback = if (hitLimit) BatchFeedback.MAX_LIMIT_REACHED else state.feedback
            )
        }
        if (newlyAdded.isNotEmpty()) {
            loadThumbnailsFor(newlyAdded)
        }
        if (wasEmpty && limited.isNotEmpty()) {
            scheduleActivePreviewRender(debounceMs = 0L)
        }
    }

    fun removePhotoAt(index: Int) {
        val current = _uiState.value.photoUris
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        val nextIndex = if (updated.isEmpty()) 0 else _uiState.value.selectedIndex.coerceAtMost(updated.lastIndex)
        val selectionChanged = updated.getOrNull(nextIndex) != current.getOrNull(_uiState.value.selectedIndex)
        _uiState.update { state ->
            state.copy(
                photoUris = updated,
                selectedIndex = nextIndex,
                activePreviewBitmap = if (updated.isEmpty()) null else state.activePreviewBitmap
            )
        }
        if (updated.isNotEmpty() && selectionChanged) {
            scheduleActivePreviewRender(debounceMs = 0L)
        }
    }

    fun setAddPickerOpen(open: Boolean) {
        _uiState.update { it.copy(isAddPickerOpen = open) }
        if (open && _uiState.value.recentGalleryPhotos.isEmpty()) {
            viewModelScope.launch { loadRecentGallery() }
        }
    }

    fun selectToolTab(tab: BatchToolTab) {
        _uiState.update { it.copy(activeToolTab = tab) }
    }

    fun selectPresetTab(tab: PresetTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        schedulePresetThumbnails(force = false)
    }

    fun selectPreset(preset: CameraPreset) {
        _uiState.update { state ->
            val nextFx = if (preset.isOriginal) {
                OpticalFxState(dateStampEnabled = state.opticalFx.dateStampEnabled)
            } else {
                preset.defaultOpticalFx.copy(dateStampEnabled = state.opticalFx.dateStampEnabled)
            }
            state.copy(
                activePreset = preset,
                intensity = 1.0f,
                opticalFx = nextFx
            )
        }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun updateIntensity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _uiState.update { it.copy(intensity = clamped) }
        scheduleActivePreviewRender(debounceMs = 36L)
    }

    fun cycleGrain() {
        _uiState.update { state ->
            val next = when (state.opticalFx.grain) {
                GrainLevel.OFF -> GrainLevel.SOFT
                GrainLevel.SOFT -> GrainLevel.COARSE
                GrainLevel.COARSE -> GrainLevel.OFF
            }
            state.copy(opticalFx = state.opticalFx.copy(grain = next))
        }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun toggleGlow() {
        _uiState.update { state ->
            state.copy(opticalFx = state.opticalFx.copy(glowEnabled = !state.opticalFx.glowEnabled))
        }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun toggleDateStamp() {
        _uiState.update { state ->
            state.copy(opticalFx = state.opticalFx.copy(dateStampEnabled = !state.opticalFx.dateStampEnabled))
        }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun updateSignatureFrame(enabled: Boolean, style: SignatureFrameStyle) {
        _uiState.update {
            it.copy(signatureFrame = SignatureFrameConfig(enabled = enabled, style = style))
        }
        scheduleActivePreviewRender(debounceMs = 0L)
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    fun dismissExportResult() {
        _uiState.update { it.copy(exportResult = null) }
    }

    fun cancelExport() {
        exportCancelled.set(true)
    }

    fun startBatchExport() {
        if (isExportingSync) return
        val snapshot = _uiState.value
        if (snapshot.photoUris.isEmpty()) return
        isExportingSync = true
        exportCancelled.set(false)
        _uiState.update {
            it.copy(
                isExporting = true,
                exportProgress = null,
                exportResult = null,
                feedback = null
            )
        }
        viewModelScope.launch {
            try {
                if (!hasEnoughStorage(MIN_EXPORT_BYTES)) {
                    _uiState.update { it.copy(isExporting = false, feedback = BatchFeedback.LOW_STORAGE) }
                    return@launch
                }
                val result = batchExportPhotos(
                    sourceUris = snapshot.photoUris,
                    preset = snapshot.activePreset,
                    tweak = SimpleTweak(intensity = snapshot.intensity),
                    opticalFx = snapshot.opticalFx,
                    frameConfig = snapshot.signatureFrame,
                    deviceMarketingName = deviceIdentity.marketingName,
                    resolveDateStamp = ::resolveDateStampForUri,
                    isCancelled = { exportCancelled.get() },
                    onProgress = { progress ->
                        _uiState.update { it.copy(exportProgress = progress) }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        isExporting = false,
                        exportResult = if (result.savedUris.isNotEmpty() || result.cancelled) result else null,
                        feedback = if (result.savedUris.isEmpty() && !result.cancelled) {
                            BatchFeedback.EXPORT_FAILED
                        } else {
                            state.feedback
                        }
                    )
                }
            } finally {
                isExportingSync = false
            }
        }
    }

    private suspend fun loadRecentGallery() {
        val photos = withContext(ioDispatcher) {
            listGalleryPhotos(36).filter { !it.isVideo }
        }
        _uiState.update { it.copy(recentGalleryPhotos = photos) }
        val loaded = withContext(ioDispatcher) {
            photos.take(24).mapNotNull { item ->
                loadThumbnail(item.uri)?.let { bmp -> item.uri to bmp }
            }.toMap()
        }
        if (loaded.isNotEmpty()) {
            _uiState.update { it.copy(recentThumbnails = it.recentThumbnails + loaded) }
        }
    }

    private fun loadThumbnailsFor(uris: List<MediaUri>) {
        viewModelScope.launch(ioDispatcher) {
            for (uri in uris) {
                if (_uiState.value.thumbnails.containsKey(uri)) continue
                val bmp = loadThumbnail(uri) ?: continue
                _uiState.update { state ->
                    state.copy(thumbnails = state.thumbnails + (uri to bmp))
                }
            }
        }
    }

    private fun scheduleActivePreviewRender(debounceMs: Long) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val state = _uiState.value
            val uri = state.activeUri ?: return@launch
            _uiState.update { it.copy(isRenderingPreview = true) }

            val original = getOrLoadOriginal(uri)
            if (original == null) {
                _uiState.update { it.copy(isRenderingPreview = false) }
                return@launch
            }
            if (lastPresetThumbUri != uri) {
                lastPresetThumbUri = uri
                schedulePresetThumbnails(force = true)
            }

            val grade = SliderMapper.resolveGrade(
                preset = state.activePreset,
                tweak = SimpleTweak(intensity = state.intensity),
                opticalFx = state.opticalFx
            )
            val lut = state.activePreset.lutAssetPath?.let { path ->
                withContext(ioDispatcher) { loadLut(path) }
            }
            val dateStamp = if (state.opticalFx.dateStampEnabled) resolveDateStampForUri(uri) else null
            val framePresetName = if (state.activePreset.isOriginal) {
                GekkaConstants.Brand.FRAME_BRAND_MARK
            } else {
                state.activePreset.name
            }
            val rendered = withContext(ioDispatcher) {
                renderPreview(
                    original,
                    grade,
                    lut,
                    state.signatureFrame,
                    deviceIdentity.marketingName,
                    framePresetName,
                    dateStamp,
                    PhotoCropTransform.IDENTITY
                )
            }
            _uiState.update {
                it.copy(
                    activePreviewBitmap = rendered ?: original,
                    isRenderingPreview = false
                )
            }
        }
    }

    private fun schedulePresetThumbnails(force: Boolean) {
        val uri = _uiState.value.activeUri ?: return
        val original = previewOriginals[uri] ?: return
        val visible = _uiState.value.visiblePresets
        val missing = if (force) visible else visible.filter { !_uiState.value.presetThumbnails.containsKey(it.id) }
        if (missing.isEmpty()) return
        thumbRenderJob?.cancel()
        thumbRenderJob = viewModelScope.launch(ioDispatcher) {
            val generated = renderPresetThumbnails(original, missing)
            if (generated.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        presetThumbnails = if (force) generated else state.presetThumbnails + generated
                    )
                }
            }
        }
    }

    private suspend fun getOrLoadOriginal(uri: MediaUri): Bitmap? {
        previewOriginals[uri]?.takeIf { !it.isRecycled }?.let { return it }
        val decoded = withContext(ioDispatcher) { loadOriginalPreview(uri) } ?: return null
        previewOriginals[uri] = decoded
        while (previewOriginals.size > MAX_CACHED_ORIGINALS) {
            val eldestKey = previewOriginals.entries.firstOrNull()?.key ?: break
            if (eldestKey == uri) break
            previewOriginals.remove(eldestKey)
        }
        return decoded
    }

    private suspend fun resolveDateStampForUri(uri: MediaUri): String {
        photoDateStampCache[uri]?.let { return it }
        val epochMs = withContext(ioDispatcher) { loadPhotoDateTakenMs(uri) } ?: System.currentTimeMillis()
        val formatted = DateStampFormatter.format(epochMs)
        photoDateStampCache[uri] = formatted
        return formatted
    }

    override fun onCleared() {
        renderJob?.cancel()
        thumbRenderJob?.cancel()
        previewOriginals.clear()
    }

    companion object {
        private const val MAX_CACHED_ORIGINALS = 5
        private const val MIN_EXPORT_BYTES = 16L * 1024L * 1024L
    }
}
