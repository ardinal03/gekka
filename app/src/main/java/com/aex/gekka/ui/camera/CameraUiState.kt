package com.aex.gekka.ui.camera

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.model.TimerOption
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList

@Immutable
sealed interface CameraFeedback {
    data object PhotoSaved : CameraFeedback
    data object SnapshotSaved : CameraFeedback
    data object VideoSaved : CameraFeedback
    data object VideoInterruptedSaved : CameraFeedback
    data object VideoMutedNoMic : CameraFeedback
    data object VideoBackConfirm : CameraFeedback
    data object VideoPauseFailed : CameraFeedback
    data object VideoFailed : CameraFeedback
    data object CaptureFailed : CameraFeedback
    data object CameraUnavailable : CameraFeedback
    data object LowStorage : CameraFeedback
    data object DevelopQueueFull : CameraFeedback
    data object ThermalThrottle : CameraFeedback
    data object SceneBoostReset : CameraFeedback
    data class PresetSaved(val name: String) : CameraFeedback
}

@Stable
data class PresetUiSlice(
    val presets: ImmutableList<CameraPreset> = BuiltInPresets.ALL.toImmutableList(),
    val activePreset: CameraPreset = BuiltInPresets.DEFAULT,
    val activePresetTab: PresetTab = PresetTab.DAILY_PICKS,
    val tweak: SimpleTweak = SimpleTweak.DEFAULT,
    val opticalFx: OpticalFxState = BuiltInPresets.DEFAULT.defaultOpticalFx,
    val resolvedGrade: ResolvedShaderGrade,
    val activeLutData: CubeLutData? = null,
    val presetThumbnails: ImmutableMap<String, Bitmap> = persistentMapOf(),
    val presetSwipeBannerName: String? = null,
    val presetSwipeBannerId: Long = 0L
)

@Immutable
data class OpticsUiSlice(
    val availableBackLenses: ImmutableList<LensType> = persistentListOf(LensType.WIDE),
    val hasFrontCamera: Boolean = false,
    val hasBackFlashUnit: Boolean = true,
    val activeLens: LensType = LensType.WIDE,
    val currentZoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 10.0f,
    val exposureOffset: Int = 0,
    val baselineExposureOffset: Int = 0,
    val evRange: IntRange = -2..2,
    val isAeAfLocked: Boolean = false,
    val proModeEnabled: Boolean = false,
    val proOverrides: ProOverrides = ProOverrides(),
    val isoRange: IntRange = 50..3200,
    val shutterRangeNanos: LongRange = 250_000L..1_000_000_000L,
    val maxFocusDiopters: Float = 10.0f
)

@Stable
data class CaptureUiSlice(
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val photoAspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val activeSceneBoost: PhotoSceneBoost = PhotoSceneBoost.STANDARD,
    val availableSceneBoosts: ImmutableList<PhotoSceneBoost> = persistentListOf(PhotoSceneBoost.STANDARD),
    val organicBurstProgress: Float? = null,
    val isSelfieScreenFlashActive: Boolean = false,
    val isCapturing: Boolean = false,
    val pendingDevelopCount: Int = 0,
    val countdownSeconds: Int = 0,
    val lastSavedUri: MediaUri? = null,
    val lastPhotoThumbnail: Bitmap? = null
)

@Immutable
data class VideoUiSlice(
    val videoQuality: VideoQualityOption = VideoQualityOption.UHD_4K_30,
    val supportedVideoQualities: ImmutableList<VideoQualityOption> = VideoQualityOption.entries.toImmutableList(),
    val videoStabilizationEnabled: Boolean = true,
    val recordVideoAudio: Boolean = true,
    val isRecordingVideo: Boolean = false,
    val isRecordingVideoWithAudio: Boolean = true,
    val isVideoPaused: Boolean = false,
    val isFlippingCameraWhilePaused: Boolean = false,
    val isTakingVideoSnapshot: Boolean = false,
    val isTransitioningVideo: Boolean = false,
    val recordingSeconds: Int = 0
)

@Immutable
data class OverlayUiSlice(
    val gridEnabled: Boolean = false,
    val cameraSoundEnabled: Boolean = false,
    val mirrorFrontCamera: Boolean = true,
    val keepOriginalPhoto: Boolean = false,
    val saveOrganicDng: Boolean = false,
    val activeHint: SmartHint? = null,
    val showStandardModeBanner: Boolean = false,
    val showSwipeWhisper: Boolean = false,
    val isQuickTrayOpen: Boolean = false,
    val isLookDrawerOpen: Boolean = false,
    val isTweakSheetOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val isSettingsSheetOpen: Boolean = false,
    val feedback: CameraFeedback? = null,
    val feedbackId: Long = 0L
)

@Stable
data class CameraUiState(
    val deviceIdentity: DeviceIdentity,
    val deviceRotationDegrees: Int = 0,
    val powerPolicy: ViewfinderPowerPolicy = ViewfinderPowerPolicy.FULL_POWER,
    val volumeShutterEventSeq: Long = 0L,
    val preset: PresetUiSlice,
    val optics: OpticsUiSlice = OpticsUiSlice(),
    val capture: CaptureUiSlice = CaptureUiSlice(),
    val video: VideoUiSlice = VideoUiSlice(),
    val overlay: OverlayUiSlice = OverlayUiSlice()
) {
    // Delegating read-only properties for source compatibility across tests & thin callers
    val presets: ImmutableList<CameraPreset> get() = preset.presets
    val activePreset: CameraPreset get() = preset.activePreset
    val activePresetTab: PresetTab get() = preset.activePresetTab
    val tweak: SimpleTweak get() = preset.tweak
    val opticalFx: OpticalFxState get() = preset.opticalFx
    val resolvedGrade: ResolvedShaderGrade get() = preset.resolvedGrade
    val activeLutData: CubeLutData? get() = preset.activeLutData
    val presetThumbnails: ImmutableMap<String, Bitmap> get() = preset.presetThumbnails
    val presetSwipeBannerName: String? get() = preset.presetSwipeBannerName
    val presetSwipeBannerId: Long get() = preset.presetSwipeBannerId

    val availableBackLenses: ImmutableList<LensType> get() = optics.availableBackLenses
    val hasFrontCamera: Boolean get() = optics.hasFrontCamera
    val hasBackFlashUnit: Boolean get() = optics.hasBackFlashUnit
    val activeLens: LensType get() = optics.activeLens
    val currentZoomRatio: Float get() = optics.currentZoomRatio
    val minZoomRatio: Float get() = optics.minZoomRatio
    val maxZoomRatio: Float get() = optics.maxZoomRatio
    val exposureOffset: Int get() = optics.exposureOffset
    val baselineExposureOffset: Int get() = optics.baselineExposureOffset
    val evRange: IntRange get() = optics.evRange
    val isAeAfLocked: Boolean get() = optics.isAeAfLocked
    val proModeEnabled: Boolean get() = optics.proModeEnabled
    val proOverrides: ProOverrides get() = optics.proOverrides
    val isoRange: IntRange get() = optics.isoRange
    val shutterRangeNanos: LongRange get() = optics.shutterRangeNanos
    val maxFocusDiopters: Float get() = optics.maxFocusDiopters

    val captureMode: CaptureMode get() = capture.captureMode
    val flashMode: FlashMode get() = capture.flashMode
    val timerOption: TimerOption get() = capture.timerOption
    val photoAspectRatio: PhotoAspectRatio get() = capture.photoAspectRatio
    val signatureFrame: SignatureFrameConfig get() = capture.signatureFrame
    val activeSceneBoost: PhotoSceneBoost get() = capture.activeSceneBoost
    val availableSceneBoosts: ImmutableList<PhotoSceneBoost> get() = capture.availableSceneBoosts
    val organicBurstProgress: Float? get() = capture.organicBurstProgress
    val isSelfieScreenFlashActive: Boolean get() = capture.isSelfieScreenFlashActive
    val isCapturing: Boolean get() = capture.isCapturing
    val pendingDevelopCount: Int get() = capture.pendingDevelopCount
    val countdownSeconds: Int get() = capture.countdownSeconds
    val lastSavedUri: MediaUri? get() = capture.lastSavedUri
    val lastPhotoThumbnail: Bitmap? get() = capture.lastPhotoThumbnail

    val videoQuality: VideoQualityOption get() = video.videoQuality
    val supportedVideoQualities: ImmutableList<VideoQualityOption> get() = video.supportedVideoQualities
    val videoStabilizationEnabled: Boolean get() = video.videoStabilizationEnabled
    val recordVideoAudio: Boolean get() = video.recordVideoAudio
    val isRecordingVideo: Boolean get() = video.isRecordingVideo
    val isRecordingVideoWithAudio: Boolean get() = video.isRecordingVideoWithAudio
    val isVideoPaused: Boolean get() = video.isVideoPaused
    val isFlippingCameraWhilePaused: Boolean get() = video.isFlippingCameraWhilePaused
    val isTakingVideoSnapshot: Boolean get() = video.isTakingVideoSnapshot
    val isTransitioningVideo: Boolean get() = video.isTransitioningVideo
    val recordingSeconds: Int get() = video.recordingSeconds

    val gridEnabled: Boolean get() = overlay.gridEnabled
    val cameraSoundEnabled: Boolean get() = overlay.cameraSoundEnabled
    val mirrorFrontCamera: Boolean get() = overlay.mirrorFrontCamera
    val keepOriginalPhoto: Boolean get() = overlay.keepOriginalPhoto
    val saveOrganicDng: Boolean get() = overlay.saveOrganicDng
    val activeHint: SmartHint? get() = overlay.activeHint
    val showStandardModeBanner: Boolean get() = overlay.showStandardModeBanner
    val showSwipeWhisper: Boolean get() = overlay.showSwipeWhisper
    val isQuickTrayOpen: Boolean get() = overlay.isQuickTrayOpen
    val isLookDrawerOpen: Boolean get() = overlay.isLookDrawerOpen
    val isTweakSheetOpen: Boolean get() = overlay.isTweakSheetOpen
    val isSavePresetDialogOpen: Boolean get() = overlay.isSavePresetDialogOpen
    val isSettingsSheetOpen: Boolean get() = overlay.isSettingsSheetOpen
    val feedback: CameraFeedback? get() = overlay.feedback
    val feedbackId: Long get() = overlay.feedbackId
}
