package com.aex.gekka.ui.editor

import android.graphics.Bitmap
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * Conflated GPU/offscreen preview renderer and preset-thumbnail generator for [GalleryEditorViewModel].
 */
internal class EditorPreviewRenderer(
    private val uiState: MutableStateFlow<GalleryEditorUiState>,
    private val deviceIdentity: DeviceIdentity,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val getSourceDateTakenMs: () -> Long?
) {

    private var previewRenderJob: Job? = null
    private var previewRenderDirty: Boolean = false
    private var presetThumbJob: Job? = null
    private var presetThumbSeedSource: Bitmap? = null
    private var activeLutCache: Pair<String?, CubeLutData?> = null to null

    fun cancelPreviewRender() {
        previewRenderDirty = false
        previewRenderJob?.cancel()
        previewRenderJob = null
    }

    fun cancelAll() {
        cancelPreviewRender()
        presetThumbJob?.cancel()
        presetThumbJob = null
    }

    /**
     * Conflated latest-state render pump: renders immediately on the first change and marks
     * [previewRenderDirty] while a GPU frame is in flight instead of cancelling and starving at
     * 120Hz/240Hz touch sampling rates.
     */
    fun schedulePreviewRender(debounceMs: Long) {
        previewRenderDirty = true
        if (previewRenderJob?.isActive == true) return
        previewRenderJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs.milliseconds)
            while (previewRenderDirty) {
                previewRenderDirty = false
                val state = uiState.value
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
                    DateStampFormatter.format(getSourceDateTakenMs() ?: System.currentTimeMillis())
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

                if (uiState.value.originalBitmap === original && uiState.value.hasAppliedEdit) {
                    uiState.update { it.copy(gradedBitmap = nextGraded) }
                } else if (nextGraded !== original && !nextGraded.isRecycled) {
                    nextGraded.recycle()
                }
            }
        }
    }

    fun generateEditorPresetThumbnailsForActiveTab() {
        val state = uiState.value
        val source = state.originalBitmap?.takeIf { !it.isRecycled } ?: return
        val existingCache = if (presetThumbSeedSource === source) {
            state.presetThumbnails
        } else {
            presetThumbSeedSource = source
            uiState.update { it.copy(presetThumbnails = persistentMapOf()) }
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
                    uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedFirst).toImmutableMap())
                    }
                }
            }
            if (secondBatch.isNotEmpty() && presetThumbSeedSource === source) {
                val renderedRest = runSuspendCatching {
                    galleryPreviewFacade.renderEditorPresetThumbnails(source, secondBatch)
                }.getOrDefault(emptyMap())
                if (renderedRest.isNotEmpty() && presetThumbSeedSource === source) {
                    uiState.update { current ->
                        current.copy(presetThumbnails = (current.presetThumbnails + renderedRest).toImmutableMap())
                    }
                }
            }
        }
    }
}
