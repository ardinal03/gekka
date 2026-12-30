package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.BatchExportProgress
import com.aex.gekka.domain.model.BatchExportResult
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Serially exports up to [GekkaConstants.Storage.MAX_BATCH_PHOTOS] photos with one unified
 * preset, intensity, Optical FX, and Signature Frame into `DCIM/Gekka` without overwriting originals.
 *
 * Loads the `.cube` LUT once per batch and checks [isCancelled] between photos for responsive,
 * memory-safe cancellation.
 */
class BatchExportPhotosUseCase(
    private val presetRepository: PresetRepository,
    private val mediaRepository: MediaRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend operator fun invoke(
        sourceUris: List<MediaUri>,
        preset: CameraPreset,
        tweak: SimpleTweak,
        opticalFx: OpticalFxState,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        resolveDateStamp: suspend (MediaUri) -> String? = { null },
        isCancelled: () -> Boolean = { false },
        onProgress: (BatchExportProgress) -> Unit = {}
    ): BatchExportResult {
        val batch = sourceUris
            .asSequence()
            .filter { it.value.isNotBlank() }
            .distinct()
            .take(GekkaConstants.Storage.MAX_BATCH_PHOTOS)
            .toList()
        if (batch.isEmpty()) {
            return BatchExportResult(savedUris = emptyList(), failedCount = 0, cancelled = false)
        }

        val resolvedGrade = SliderMapper.resolveGrade(preset, tweak, opticalFx)
        val lutData = preset.lutAssetPath?.let { path ->
            withContext(ioDispatcher) { presetRepository.loadLut(path) }
        }
        val framePresetName = if (preset.isOriginal) GekkaConstants.Brand.FRAME_BRAND_MARK else preset.name

        val saved = mutableListOf<MediaUri>()
        var failed = 0
        var cancelled = false

        for ((index, uri) in batch.withIndex()) {
            if (isCancelled()) {
                cancelled = true
                break
            }
            val dateStamp = if (opticalFx.dateStampEnabled) resolveDateStamp(uri) else null
            val exported = runCatching {
                mediaRepository.exportGradedPhoto(
                    sourceUri = uri,
                    grade = resolvedGrade,
                    lutData = lutData,
                    presetName = framePresetName,
                    frameConfig = frameConfig,
                    deviceMarketingName = deviceMarketingName,
                    dateStampText = dateStamp,
                    cropTransform = PhotoCropTransform.IDENTITY
                )
            }.getOrNull()

            if (exported != null) {
                saved += exported
            } else {
                failed += 1
            }

            onProgress(
                BatchExportProgress(
                    completedCount = index + 1,
                    totalCount = batch.size,
                    savedCount = saved.size,
                    failedCount = failed
                )
            )
        }

        return BatchExportResult(
            savedUris = saved,
            failedCount = failed,
            cancelled = cancelled
        )
    }
}
