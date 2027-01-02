package com.aex.gekka.ui.editor

import android.graphics.Bitmap
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.usecase.ExtractVideoFrameUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.TrimVideoUseCase
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates video trim (with Media3 [GekkaMedia3GlEffect] parity, progress & cancellation)
 * and 1-tap video frame extraction for [GalleryEditorViewModel].
 */
internal class EditorVideoCoordinator(
    private val uiState: MutableStateFlow<GalleryEditorUiState>,
    private val mediaRepository: MediaRepository,
    private val resolveShaderGrade: ResolveShaderGradeUseCase,
    private val trimVideo: TrimVideoUseCase,
    private val extractVideoFrame: ExtractVideoFrameUseCase,
    private val galleryPreviewFacade: GalleryPreviewFacade,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val nextFeedbackId: () -> Long,
    private val onRefreshGallery: (focusUri: MediaUri?) -> Unit
) {
    private var trimJob: Job? = null
    private var frameGrabJob: Job? = null

    fun openVideoTrim() {
        val state = uiState.value
        val active = state.galleryPhotos.getOrNull(state.currentPhotoIndex) ?: return
        if (!active.isVideo || state.isSavingTrim) return
        uiState.update { it.copy(isTrimmingVideo = true, trimProgress = 0f) }
    }

    fun closeVideoTrim() {
        if (_isSavingTrim()) return
        uiState.update { it.copy(isTrimmingVideo = false, trimProgress = 0f) }
    }

    fun cancelTrim() {
        trimJob?.cancel()
        trimJob = null
        uiState.update { it.copy(isSavingTrim = false, trimProgress = 0f) }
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
        val state = uiState.value
        if (state.isSavingTrim) return
        val active = state.galleryPhotos.getOrNull(state.currentPhotoIndex) ?: return
        if (!active.isVideo) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_TRIM_STORAGE_BYTES)) {
            uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = nextFeedbackId()
                )
            }
            return
        }
        val activePreset = state.activePreset
        val shouldApplyGrade = !activePreset.isOriginal ||
            state.tweak.brightness != 0f ||
            state.tweak.warmth != 0f ||
            state.tweak.clarity != 0f ||
            state.opticalFx.grain != GrainLevel.OFF ||
            state.opticalFx.glowEnabled
        val resolvedGrade = if (shouldApplyGrade) {
            resolveShaderGrade(activePreset, state.tweak, state.opticalFx)
        } else {
            null
        }
        val lutPath = activePreset.lutAssetPath
        uiState.update { it.copy(isSavingTrim = true, trimProgress = 0f) }
        trimJob?.cancel()
        trimJob = viewModelScope.launch {
            try {
                val lutData = if (resolvedGrade != null && lutPath != null) {
                    withContext(ioDispatcher) { galleryPreviewFacade.loadLut(lutPath) }
                } else {
                    null
                }
                val savedUri = withContext(ioDispatcher) {
                    trimVideo(
                        VideoTrimRequest(
                            sourceUri = active.uri,
                            startMs = startMs,
                            endMs = endMs,
                            totalDurationMs = totalDurationMs,
                            keepAudio = keepAudio,
                            grade = resolvedGrade,
                            lutData = lutData
                        ),
                        onProgress = { p ->
                            uiState.update { st -> st.copy(trimProgress = p) }
                        }
                    )
                }
                if (savedUri != null) {
                    onRefreshGallery(savedUri)
                }
                uiState.update {
                    it.copy(
                        isSavingTrim = false,
                        trimProgress = 0f,
                        isTrimmingVideo = if (savedUri != null) false else it.isTrimmingVideo,
                        feedback = if (savedUri != null) {
                            EditorFeedback.VideoTrimSaved
                        } else {
                            EditorFeedback.VideoTrimFailed
                        },
                        feedbackId = nextFeedbackId()
                    )
                }
                if (savedUri != null) {
                    onSaved(savedUri)
                }
            } finally {
                trimJob = null
            }
        }
    }

    fun grabVideoFrame(videoUri: MediaUri, positionMs: Long) {
        if (uiState.value.isGrabbingVideoFrame) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_EXPORT_STORAGE_BYTES)) {
            uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = nextFeedbackId()
                )
            }
            return
        }
        uiState.update { it.copy(isGrabbingVideoFrame = true) }
        frameGrabJob?.cancel()
        frameGrabJob = viewModelScope.launch {
            try {
                val savedUri = withContext(ioDispatcher) {
                    extractVideoFrame(videoUri, positionMs)
                }
                uiState.update {
                    it.copy(
                        isGrabbingVideoFrame = false,
                        feedback = if (savedUri != null) {
                            EditorFeedback.VideoFrameSaved
                        } else {
                            EditorFeedback.VideoFrameFailed
                        },
                        feedbackId = nextFeedbackId()
                    )
                }
                if (savedUri != null && uiState.value.sourceUri == videoUri) {
                    onRefreshGallery(videoUri)
                }
            } finally {
                frameGrabJob = null
            }
        }
    }

    fun cancelAll() {
        trimJob?.cancel()
        trimJob = null
        frameGrabJob?.cancel()
        frameGrabJob = null
    }

    private fun _isSavingTrim(): Boolean = uiState.value.isSavingTrim

    private companion object {
        const val MIN_EXPORT_STORAGE_BYTES = 25L * 1024L * 1024L
        const val MIN_TRIM_STORAGE_BYTES = 50L * 1024L * 1024L
    }
}
