package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.camera.ExposureBiasPolicy
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppliedCameraRecipe(
    val lens: LensType,
    val extension: com.aex.gekka.domain.model.ExtensionMode,
    val baselineEvSteps: Int
)

class ApplyPresetToCameraUseCase @Inject constructor(
    private val cameraGateway: CameraGateway
) {
    operator fun invoke(
        preset: CameraPreset,
        currentLens: LensType,
        deviceIdentity: DeviceIdentity,
        respectPreferredLens: Boolean = false,
        forceAutoExtension: Boolean = false
    ): LensType = applyWithResult(
        preset = preset,
        currentLens = currentLens,
        deviceIdentity = deviceIdentity,
        respectPreferredLens = respectPreferredLens,
        forceAutoExtension = forceAutoExtension
    ).lens

    fun applyWithResult(
        preset: CameraPreset,
        currentLens: LensType,
        deviceIdentity: DeviceIdentity,
        respectPreferredLens: Boolean = false,
        forceAutoExtension: Boolean = false,
        extensionOverride: com.aex.gekka.domain.model.ExtensionMode? = null
    ): AppliedCameraRecipe {
        val caps = cameraGateway.capabilities.value
        val (resolvedLens, resolvedExt) = LensSelectionPolicy.resolveHardwareRecipe(
            recipe = if (respectPreferredLens) preset.hardware else preset.hardware.copy(preferredLens = null),
            currentLens = currentLens,
            capabilities = caps
        )
        if (resolvedLens != currentLens) {
            cameraGateway.setLens(resolvedLens)
        }
        val effectiveExt = when {
            forceAutoExtension -> com.aex.gekka.domain.model.ExtensionMode.AUTO
            extensionOverride != null -> LensSelectionPolicy.resolveExtension(extensionOverride, caps)
            else -> resolvedExt
        }
        val defaultEvSteps = ExposureBiasPolicy.computeDefaultEvSteps(
            extensionMode = effectiveExt,
            presetEvOffset = preset.hardware.cameraEvOffset,
            stepEv = caps.exposureCompStepEv,
            evRange = caps.exposureCompRange
        )
        cameraGateway.setExtensionMode(effectiveExt)
        cameraGateway.setExposureOffset(defaultEvSteps)
        cameraGateway.setReduceEdgeSharpening(
            preset.hardware.reduceEdgeSharpening && deviceIdentity.applySamsungOverSharpenMitigation
        )
        return AppliedCameraRecipe(
            lens = resolvedLens,
            extension = effectiveExt,
            baselineEvSteps = defaultEvSteps
        )
    }
}

class DevelopCapturedJpegUseCase @Inject constructor(
    private val presetRepository: PresetRepository,
    private val mediaRepository: MediaRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend operator fun invoke(
        rawJpegBytes: ByteArray,
        preset: CameraPreset,
        tweak: SimpleTweak,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
        opticalFx: OpticalFxState = preset.defaultOpticalFx,
        dateStampText: String? = null,
        fullAspectOverride: Float? = null,
        mirrorHorizontal: Boolean = false,
        saveOriginalCopy: Boolean = false
    ): MediaUri? {
        val resolvedGrade = SliderMapper.resolveGrade(preset, tweak, opticalFx)
        val lutData = preset.lutAssetPath?.let { path ->
            withContext(ioDispatcher) { presetRepository.loadLut(path) }
        }
        return mediaRepository.saveCapturedJpegWithAspect(
            jpegBytes = rawJpegBytes,
            grade = resolvedGrade,
            lutData = lutData,
            presetName = preset.name,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName,
            aspectRatio = aspectRatio,
            fullAspectOverride = fullAspectOverride,
            dateStampText = dateStampText,
            mirrorHorizontal = mirrorHorizontal,
            saveOriginalCopy = saveOriginalCopy
        )
    }
}

class CaptureGradedPhotoUseCase @Inject constructor(
    private val cameraGateway: CameraGateway,
    private val presetRepository: PresetRepository,
    private val mediaRepository: MediaRepository
) {
    private val developCapturedJpeg = DevelopCapturedJpegUseCase(presetRepository, mediaRepository)

    suspend operator fun invoke(
        preset: CameraPreset,
        tweak: SimpleTweak,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
        opticalFx: OpticalFxState = preset.defaultOpticalFx,
        dateStampText: String? = null
    ): MediaUri? {
        val rawJpeg = cameraGateway.captureJpegBytes() ?: return null
        return developCapturedJpeg(
            rawJpegBytes = rawJpeg,
            preset = preset,
            tweak = tweak,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName,
            aspectRatio = aspectRatio,
            opticalFx = opticalFx,
            dateStampText = dateStampText
        )
    }
}
