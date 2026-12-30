package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.hints.SmartHintEvaluator
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SceneMetrics
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class GetDeviceIdentityUseCase {
    operator fun invoke(manufacturer: String, model: String): DeviceIdentity =
        DeviceTierClassifier.classify(manufacturer = manufacturer, model = model)
}

class ObserveAppSettingsUseCase(private val repository: PresetRepository) {
    operator fun invoke(): StateFlow<AppSettings> = repository.settings
}

class UpdateAppSettingsUseCase(private val repository: PresetRepository) {
    operator fun invoke(transform: (AppSettings) -> AppSettings) = repository.updateSettings(transform)
}

class EvaluateSmartHintUseCase(
    private val evaluator: SmartHintEvaluator = SmartHintEvaluator()
) {
    operator fun invoke(
        metrics: SceneMetrics,
        activePreset: CameraPreset,
        availableLenses: Set<LensType>,
        nowMs: Long,
        supportedExtensions: Set<ExtensionMode> = emptySet(),
        activeSceneBoost: PhotoSceneBoost = PhotoSceneBoost.STANDARD
    ): SmartHint? = evaluator.evaluate(
        metrics = metrics,
        activePreset = activePreset,
        availableLenses = availableLenses,
        nowMs = nowMs,
        supportedExtensions = supportedExtensions,
        activeSceneBoost = activeSceneBoost
    )

    fun partyFlashPrompt(activePreset: CameraPreset, flashMode: FlashMode): SmartHint? =
        evaluator.partyFlashPrompt(activePreset, flashMode)

    fun dismiss(hintId: String, nowMs: Long) = evaluator.dismiss(hintId, nowMs)
    fun resetSession() = evaluator.resetSession()
}

class ListGalleryPhotosUseCase(private val mediaRepository: MediaRepository) {
    suspend operator fun invoke(limit: Int = 60): List<GalleryPhotoItem> =
        mediaRepository.listRecentPhotos(limit)
}

class DeleteGalleryPhotoUseCase(private val mediaRepository: MediaRepository) {
    suspend operator fun invoke(uri: MediaUri): Boolean =
        mediaRepository.deleteAppPhoto(uri)
}

class ExportGradedPhotoUseCase(
    private val presetRepository: PresetRepository,
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(
        sourceUri: MediaUri,
        preset: CameraPreset,
        tweak: SimpleTweak,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        opticalFx: OpticalFxState = preset.defaultOpticalFx,
        dateStampText: String? = null,
        cropTransform: PhotoCropTransform = PhotoCropTransform.IDENTITY
    ): MediaUri? {
        val resolvedGrade = SliderMapper.resolveGrade(preset, tweak, opticalFx)
        val lutData = preset.lutAssetPath?.let { path ->
            withContext(Dispatchers.IO) { presetRepository.loadLut(path) }
        }
        return mediaRepository.exportGradedPhoto(
            sourceUri = sourceUri,
            grade = resolvedGrade,
            lutData = lutData,
            presetName = preset.name,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName,
            dateStampText = dateStampText,
            cropTransform = cropTransform
        )
    }
}
