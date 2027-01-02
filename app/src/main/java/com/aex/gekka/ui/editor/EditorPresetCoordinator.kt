package com.aex.gekka.ui.editor

import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.util.rethrowIfCancellation
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Coordinates custom preset saving and `.cube` LUT import for [GalleryEditorViewModel].
 */
internal class EditorPresetCoordinator(
    private val uiState: MutableStateFlow<GalleryEditorUiState>,
    private val saveCustomPreset: SaveCustomPresetUseCase,
    private val importCubeLut: ImportCubeLutUseCase,
    private val contentUriResolver: ContentUriResolver,
    private val historyManager: EditorHistoryManager,
    private val previewRenderer: EditorPreviewRenderer,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val nextFeedbackId: () -> Long,
    private val captureSnapshot: (GalleryEditorUiState) -> EditSnapshot
) {
    private var isSavingCustomPreset: Boolean = false
    private var lutImportJob: Job? = null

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
                historyManager.push(captureSnapshot(uiState.value))
                uiState.update { current ->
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
                        opticalFx = current.opticalFx,
                        hasAppliedEdit = true,
                        canUndo = historyManager.canUndo,
                        canRedo = false,
                        isSavePresetDialogOpen = false,
                        isTweakSheetOpen = false,
                        feedback = EditorFeedback.PresetSaved(saved.name),
                        feedbackId = nextFeedbackId()
                    )
                }
                previewRenderer.generateEditorPresetThumbnailsForActiveTab()
                previewRenderer.schedulePreviewRender(debounceMs = 0L)
            } catch (e: Throwable) {
                e.rethrowIfCancellation()
                Timber.w(e, "Failed to save custom preset from editor")
                uiState.update {
                    it.copy(
                        isSavePresetDialogOpen = false,
                        feedback = EditorFeedback.PresetSaveFailed,
                        feedbackId = nextFeedbackId()
                    )
                }
            } finally {
                isSavingCustomPreset = false
            }
        }
    }

    fun importCubeLutFromUri(uriString: String, displayName: String? = null) {
        lutImportJob?.cancel()
        lutImportJob = viewModelScope.launch {
            val imported = withContext(ioDispatcher) {
                runSuspendCatching {
                    val stream = contentUriResolver.openInputStream(uriString) ?: return@runSuspendCatching null
                    val resolvedName = displayName ?: contentUriResolver.resolveDisplayName(uriString)
                    stream.use { importCubeLut(resolvedName, it) }
                }.getOrNull()
            }
            if (imported != null) {
                historyManager.push(captureSnapshot(uiState.value))
                uiState.update {
                    it.copy(
                        activePreset = imported,
                        activePresetTab = PresetTab.CUSTOM,
                        tweak = SimpleTweak.DEFAULT,
                        opticalFx = imported.defaultOpticalFx,
                        hasAppliedEdit = true,
                        canUndo = historyManager.canUndo,
                        canRedo = false,
                        feedback = EditorFeedback.LutImported(imported.name),
                        feedbackId = nextFeedbackId()
                    )
                }
                if (uiState.value.isEditing) {
                    previewRenderer.generateEditorPresetThumbnailsForActiveTab()
                }
                previewRenderer.schedulePreviewRender(debounceMs = 0L)
            } else {
                uiState.update {
                    it.copy(
                        feedback = EditorFeedback.LutImportFailed,
                        feedbackId = nextFeedbackId()
                    )
                }
            }
        }
    }

    fun cancelAll() {
        lutImportJob?.cancel()
        lutImportJob = null
    }
}
