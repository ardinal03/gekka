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
data class CameraUiState(
    val deviceIdentity: DeviceIdentity,
    val presets: ImmutableList<CameraPreset> = BuiltInPresets.ALL.toImmutableList(),
    val activePreset: CameraPreset = BuiltInPresets.DEFAULT,
    val activePresetTab: PresetTab = PresetTab.DAILY_PICKS,
    val tweak: SimpleTweak = SimpleTweak.DEFAULT,
    val opticalFx: OpticalFxState = BuiltInPresets.DEFAULT.defaultOpticalFx,
    val resolvedGrade: ResolvedShaderGrade,
    val activeLutData: CubeLutData? = null,
    val deviceRotationDegrees: Int = 0,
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
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val gridEnabled: Boolean = false,
    val cameraSoundEnabled: Boolean = false,
    val photoAspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val videoQuality: VideoQualityOption = VideoQualityOption.UHD_4K_30,
    val supportedVideoQualities: ImmutableList<VideoQualityOption> = VideoQualityOption.entries.toImmutableList(),
    val videoStabilizationEnabled: Boolean = true,
    val recordVideoAudio: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val keepOriginalPhoto: Boolean = false,
    val saveOrganicDng: Boolean = false,
    val activeSceneBoost: PhotoSceneBoost = PhotoSceneBoost.STANDARD,
    val availableSceneBoosts: ImmutableList<PhotoSceneBoost> = persistentListOf(PhotoSceneBoost.STANDARD),
    val organicBurstProgress: Float? = null,
    val isSelfieScreenFlashActive: Boolean = false,
    val presetThumbnails: ImmutableMap<String, Bitmap> = persistentMapOf(),
    val activeHint: SmartHint? = null,
    val showStandardModeBanner: Boolean = false,
    val showSwipeWhisper: Boolean = false,
    val proModeEnabled: Boolean = false,
    val proOverrides: ProOverrides = ProOverrides(),
    val isoRange: IntRange = 50..3200,
    val shutterRangeNanos: LongRange = 250_000L..1_000_000_000L,
    val maxFocusDiopters: Float = 10.0f,
    val isCapturing: Boolean = false,
    val pendingDevelopCount: Int = 0,
    val powerPolicy: ViewfinderPowerPolicy = ViewfinderPowerPolicy.FULL_POWER,
    val isRecordingVideo: Boolean = false,
    val isRecordingVideoWithAudio: Boolean = true,
    val isVideoPaused: Boolean = false,
    val isFlippingCameraWhilePaused: Boolean = false,
    val isTakingVideoSnapshot: Boolean = false,
    val isTransitioningVideo: Boolean = false,
    val isAeAfLocked: Boolean = false,
    val recordingSeconds: Int = 0,
    val countdownSeconds: Int = 0,
    val lastSavedUri: MediaUri? = null,
    val lastPhotoThumbnail: Bitmap? = null,
    val isQuickTrayOpen: Boolean = false,
    val isLookDrawerOpen: Boolean = false,
    val isTweakSheetOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val isSettingsSheetOpen: Boolean = false,
    val presetSwipeBannerName: String? = null,
    val presetSwipeBannerId: Long = 0L,
    val volumeShutterEventSeq: Long = 0L,
    val feedback: CameraFeedback? = null,
    val feedbackId: Long = 0L
)
