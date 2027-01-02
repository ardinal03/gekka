package com.aex.gekka.ui.editor

import androidx.compose.runtime.Immutable
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.usecase.ExportGradedPhotoUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates graded photo export in `@ApplicationScope` without capturing [GalleryEditorUiState]
 * or any [android.graphics.Bitmap] instances across ViewModel teardown.
 */
internal class EditorExportCoordinator(
    private val uiState: MutableStateFlow<GalleryEditorUiState>,
    private val deviceIdentity: DeviceIdentity,
    private val mediaRepository: MediaRepository,
    private val exportGradedPhoto: ExportGradedPhotoUseCase,
    private val teardownScope: CoroutineScope,
    private val startInEditMode: Boolean,
    private val getSourceDateTakenMs: () -> Long?,
    private val nextFeedbackId: () -> Long,
    private val onRefreshGallery: () -> Unit
) {
    @Immutable
    private data class ExportRequest(
        val sourceUri: MediaUri,
        val preset: CameraPreset,
        val tweak: SimpleTweak,
        val frameConfig: SignatureFrameConfig,
        val deviceMarketingName: String,
        val opticalFx: OpticalFxState,
        val dateStampText: String?,
        val cropTransform: PhotoCropTransform
    )

    fun exportToGallery() {
        val snapshot = uiState.value
        if (snapshot.isExporting || snapshot.originalBitmap == null) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_EXPORT_STORAGE_BYTES)) {
            uiState.update {
                it.copy(
                    feedback = EditorFeedback.LowStorage,
                    feedbackId = nextFeedbackId()
                )
            }
            return
        }
        val dateStampText = if (snapshot.opticalFx.dateStampEnabled) {
            DateStampFormatter.format(getSourceDateTakenMs() ?: System.currentTimeMillis())
        } else {
            null
        }
        val request = ExportRequest(
            sourceUri = snapshot.sourceUri,
            preset = snapshot.activePreset,
            tweak = snapshot.tweak,
            frameConfig = snapshot.signatureFrame,
            deviceMarketingName = deviceIdentity.marketingName,
            opticalFx = snapshot.opticalFx,
            dateStampText = dateStampText,
            cropTransform = snapshot.cropTransform
        )
        uiState.update { it.copy(isExporting = true) }
        teardownScope.launch {
            try {
                val exported = withContext(NonCancellable) {
                    exportGradedPhoto(
                        sourceUri = request.sourceUri,
                        preset = request.preset,
                        tweak = request.tweak,
                        frameConfig = request.frameConfig,
                        deviceMarketingName = request.deviceMarketingName,
                        opticalFx = request.opticalFx,
                        dateStampText = request.dateStampText,
                        cropTransform = request.cropTransform
                    )
                }
                uiState.update {
                    it.copy(
                        hasAppliedEdit = if (exported != null) false else it.hasAppliedEdit,
                        lastExportedUri = exported ?: it.lastExportedUri,
                        feedback = if (exported != null) EditorFeedback.ExportSaved else EditorFeedback.ExportFailed,
                        feedbackId = nextFeedbackId()
                    )
                }
                if (exported != null && !startInEditMode) {
                    onRefreshGallery()
                }
            } finally {
                uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    private companion object {
        const val MIN_EXPORT_STORAGE_BYTES = 25L * 1024L * 1024L
    }
}
