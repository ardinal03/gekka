package com.aex.noctis.ui.editor

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.PresetTab
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.DateStampFormatter
import com.aex.noctis.domain.usecase.ExportGradedPhotoUseCase
import com.aex.noctis.domain.usecase.ImportCubeLutUseCase
import com.aex.noctis.domain.usecase.ObserveAppSettingsUseCase
import com.aex.noctis.domain.usecase.ObservePresetsUseCase
import com.aex.noctis.domain.usecase.ResolveShaderGradeUseCase
import com.aex.noctis.domain.usecase.SaveCustomPresetUseCase
import com.aex.noctis.domain.usecase.ToggleFavoritePresetUseCase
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
import java.io.InputStream

/**
 * ViewModel for the Gallery Re-Preset Editor.
 * Reuses the exact same GLSL shader math via injected preview renderer & `:domain` export Use Case.
 */
class GalleryEditorViewModel(
    private val sourceUri: MediaUri,
    private val deviceIdentity: DeviceIdentity,
    private val observePresets: ObservePresetsUseCase,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val toggleFavoritePreset: ToggleFavoritePresetUseCase,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val importCubeLut: ImportCubeLutUseCase,
    private val exportGradedPhoto: ExportGradedPhotoUseCase,
    private val loadLut: (String) -> CubeLutData?,
    private val loadOriginalPreview: suspend (MediaUri) -> Bitmap?,
    private val loadPhotoDateTakenMs: suspend (MediaUri) -> Long? = { null },
    private val renderPreview: suspend (
        Bitmap,
        ResolvedShaderGrade,
        CubeLutData?,
        SignatureFrameConfig,
        String,
        String,
        String?
    ) -> Bitmap?,
    private val openContentStream: (String) -> InputStream?,
    private val resolveDisplayName: (String) -> String? = { null }
) : ViewModel() {

    private var previewRenderJob: Job? = null
    private var photoLoadJob: Job? = null
    private var sourceDateTakenMs: Long? = null
    private var activeLutCache: Pair<String?, CubeLutData?> = null to null
    private var feedbackSeq: Long = 0L

    private val _uiState = MutableStateFlow(
        GalleryEditorUiState(
            sourceUri = sourceUri,
            deviceIdentity = deviceIdentity
        )
    )
    val uiState: StateFlow<GalleryEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val initialSettings = observeAppSettings().first()
            // Inherit user's preferred frame style (White/Black) but start OFF in Gallery Editor
            // so re-editing a photo that already has a Signature Frame never double-frames it.
            _uiState.update {
                it.copy(signatureFrame = initialSettings.signatureFrame.copy(enabled = false))
            }
        }

        viewModelScope.launch {
            observePresets().collect { presetList ->
                val activeId = _uiState.value.activePreset.id
                val current = presetList.firstOrNull { it.id == activeId }
                    ?: presetList.firstOrNull()
                    ?: BuiltInPresets.DEFAULT
                _uiState.update { state ->
                    val nextTab = if (state.activePresetTab == PresetTab.CUSTOM &&
                        PresetTab.CUSTOM !in PresetTab.visibleTabs(presetList)
                    ) {
                        PresetTab.DAILY_PICKS
                    } else {
                        state.activePresetTab
                    }
                    state.copy(
                        presets = presetList,
                        activePreset = current,
                        activePresetTab = nextTab
                    )
                }
            }
        }

        loadPhotoInternal(sourceUri)
    }

    fun loadNewSourcePhoto(newUri: MediaUri) {
        previewRenderJob?.cancel()
        photoLoadJob?.cancel()
        sourceDateTakenMs = null
        _uiState.update {
            it.copy(
                sourceUri = newUri,
                originalBitmap = null,
                gradedBitmap = null,
                isLoadingPhoto = true,
                loadFailed = false,
                hasAppliedEdit = false,
                isComparingOriginal = false,
                tweak = SimpleTweak.DEFAULT,
                opticalFx = OpticalFxState.OFF,
                signatureFrame = it.signatureFrame.copy(enabled = false)
            )
        }
        loadPhotoInternal(newUri)
    }

    private fun loadPhotoInternal(uri: MediaUri) {
        photoLoadJob?.cancel()
        photoLoadJob = viewModelScope.launch {
            val loaded = loadOriginalPreview(uri)
            val dateTaken = loadPhotoDateTakenMs(uri)
            if (_uiState.value.sourceUri != uri) return@launch
            sourceDateTakenMs = dateTaken
            if (loaded == null) {
                _uiState.update { it.copy(isLoadingPhoto = false, loadFailed = true) }
            } else {
                // Show exact photo immediately without double-grading until the user chooses a preset/tweak/frame
                _uiState.update {
                    it.copy(
                        originalBitmap = loaded,
                        gradedBitmap = loaded,
                        isLoadingPhoto = false,
                        loadFailed = false,
                        hasAppliedEdit = false
                    )
                }
            }
        }
    }

    fun selectPresetTab(tab: PresetTab) {
        _uiState.update { it.copy(activePresetTab = tab) }
    }

    fun selectPreset(preset: CameraPreset) {
        _uiState.update {
            // Preserve user's explicit Date Stamp toggle in Gallery Editor (default OFF) so re-editing
            // a photo that already has a Date Stamp baked in never accidentally double-stamps it.
            val nextFx = preset.defaultOpticalFx.copy(dateStampEnabled = it.opticalFx.dateStampEnabled)
            it.copy(
                activePreset = preset,
                tweak = SimpleTweak.DEFAULT,
                opticalFx = nextFx,
                hasAppliedEdit = true
            )
        }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun cycleGrainLevel() = updateOpticalFx { it.copy(grain = it.grain.next()) }

    fun toggleGlow() = updateOpticalFx { it.copy(glowEnabled = !it.glowEnabled) }

    fun toggleDateStamp() = updateOpticalFx { it.copy(dateStampEnabled = !it.dateStampEnabled) }

    private fun updateOpticalFx(transform: (OpticalFxState) -> OpticalFxState) {
        _uiState.update { it.copy(opticalFx = transform(it.opticalFx), hasAppliedEdit = true) }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun toggleFavorite(presetId: String) {
        viewModelScope.launch(Dispatchers.IO) { toggleFavoritePreset(presetId) }
    }

    fun updateTweak(transform: (SimpleTweak) -> SimpleTweak) {
        _uiState.update { it.copy(tweak = transform(it.tweak).clamped(), hasAppliedEdit = true) }
        schedulePreviewRender(debounceMs = 45L)
    }

    fun resetTweak() {
        _uiState.update {
            it.copy(
                tweak = SimpleTweak.DEFAULT,
                opticalFx = it.activePreset.defaultOpticalFx,
                hasAppliedEdit = true
            )
        }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun cycleSignatureFrame() {
        _uiState.update { state ->
            val current = state.signatureFrame
            val next = when {
                !current.enabled -> current.copy(enabled = true, style = SignatureFrameStyle.CLEAN_WHITE)
                current.style == SignatureFrameStyle.CLEAN_WHITE -> current.copy(
                    enabled = true,
                    style = SignatureFrameStyle.MATTE_BLACK
                )
                else -> current.copy(enabled = false)
            }
            state.copy(signatureFrame = next, hasAppliedEdit = true)
        }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    fun openTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = true) }
    fun closeTweakSheet() = _uiState.update { it.copy(isTweakSheetOpen = false) }
    fun openSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = true) }
    fun closeSavePresetDialog() = _uiState.update { it.copy(isSavePresetDialogOpen = false) }
    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    fun confirmSaveCustomPreset(name: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                saveCustomPreset(
                    name = name,
                    basePreset = state.activePreset,
                    tweak = state.tweak,
                    opticalFx = state.opticalFx
                )
            }
            _uiState.update {
                it.copy(
                    activePreset = saved,
                    activePresetTab = PresetTab.CUSTOM,
                    tweak = SimpleTweak.DEFAULT,
                    opticalFx = state.opticalFx,
                    isSavePresetDialogOpen = false,
                    isTweakSheetOpen = false,
                    feedback = EditorFeedback.PresetSaved(saved.name),
                    feedbackId = ++feedbackSeq
                )
            }
            schedulePreviewRender(debounceMs = 0L)
        }
    }

    fun importCubeLutFromUri(uriString: String, displayName: String? = null) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = openContentStream(uriString) ?: return@runCatching null
                    val resolvedName = displayName ?: resolveDisplayName(uriString)
                    stream.use { importCubeLut(resolvedName, it) }
                }.getOrNull()
            }
            if (imported != null) {
                _uiState.update {
                    it.copy(
                        activePreset = imported,
                        activePresetTab = PresetTab.CUSTOM,
                        tweak = SimpleTweak.DEFAULT,
                        opticalFx = imported.defaultOpticalFx,
                        hasAppliedEdit = true,
                        feedback = EditorFeedback.LutImported(imported.name),
                        feedbackId = ++feedbackSeq
                    )
                }
                schedulePreviewRender(debounceMs = 0L)
            } else {
                _uiState.update {
                    it.copy(
                        feedback = EditorFeedback.LutImportFailed,
                        feedbackId = ++feedbackSeq
                    )
                }
            }
        }
    }

    fun exportToGallery() {
        val state = _uiState.value
        if (state.isExporting || state.originalBitmap == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val dateStampText = if (state.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format(sourceDateTakenMs ?: System.currentTimeMillis())
                } else {
                    null
                }
                val exported = exportGradedPhoto(
                    sourceUri = state.sourceUri,
                    preset = state.activePreset,
                    tweak = state.tweak,
                    frameConfig = state.signatureFrame,
                    deviceMarketingName = deviceIdentity.marketingName,
                    opticalFx = state.opticalFx,
                    dateStampText = dateStampText
                )
                _uiState.update {
                    it.copy(
                        feedback = if (exported != null) EditorFeedback.ExportSaved else EditorFeedback.ExportFailed,
                        feedbackId = ++feedbackSeq
                    )
                }
            } finally {
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    override fun onCleared() {
        previewRenderJob?.cancel()
        photoLoadJob?.cancel()
        // Never call Bitmap.recycle() manually on Bitmaps rendered by Compose: Android 12+ ART
        // NativeAllocationRegistry safely frees native pixel buffers once RenderThread drops them.
        _uiState.update { it.copy(gradedBitmap = null, originalBitmap = null) }
    }

    private fun schedulePreviewRender(debounceMs: Long) {
        previewRenderJob?.cancel()
        previewRenderJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val state = _uiState.value
            val original = state.originalBitmap ?: return@launch
            val grade = resolveShaderGrade(state.activePreset, state.tweak, state.opticalFx)
            val lutPath = state.activePreset.lutAssetPath
            val lutData = if (lutPath == activeLutCache.first) {
                activeLutCache.second
            } else {
                withContext(Dispatchers.IO) { lutPath?.let { loadLut(it) } }.also {
                    activeLutCache = lutPath to it
                }
            }
            val dateStampText = if (state.opticalFx.dateStampEnabled) {
                DateStampFormatter.format(sourceDateTakenMs ?: System.currentTimeMillis())
            } else {
                null
            }

            val nextGraded = renderPreview(
                original,
                grade,
                lutData,
                state.signatureFrame,
                deviceIdentity.marketingName,
                state.activePreset.name,
                dateStampText
            ) ?: return@launch

            _uiState.update { it.copy(gradedBitmap = nextGraded) }
        }
    }
}
