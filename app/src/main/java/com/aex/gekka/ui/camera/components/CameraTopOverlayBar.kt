package com.aex.gekka.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.ui.camera.CameraFeedback
import com.aex.gekka.ui.camera.CaptureUiSlice
import com.aex.gekka.ui.camera.OpticsUiSlice
import com.aex.gekka.ui.camera.OverlayUiSlice
import com.aex.gekka.ui.camera.VideoUiSlice
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaIcons
import com.aex.gekka.ui.theme.gekkaTopBarInsets

@Composable
internal fun CameraTopOverlayBar(
    deviceIdentity: DeviceIdentity,
    optics: OpticsUiSlice,
    capture: CaptureUiSlice,
    video: VideoUiSlice,
    overlay: OverlayUiSlice,
    isFramedMatte: Boolean,
    topVeil: Brush,
    solidBlackVeil: Brush,
    expandedTopMenu: TopBarMenu?,
    haptic: HapticFeedback,
    onExpandMenu: (TopBarMenu?) -> Unit,
    onSelectFlash: (FlashMode) -> Unit,
    onToggleVideoTorch: () -> Unit,
    onSelectTimer: (com.aex.gekka.domain.model.TimerOption) -> Unit,
    onSelectPhotoRatio: (PhotoAspectRatio) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissStandardBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isFramedMatte) solidBlackVeil else topVeil)
            .gekkaTopBarInsets()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
            contentAlignment = Alignment.Center
        ) {
            if (video.isRecordingVideo) {
                if (optics.activeLens != LensType.FRONT && optics.hasBackFlashUnit) {
                    val torchOn = capture.flashMode == FlashMode.ON
                    val torchStateText = stringResource(if (torchOn) R.string.flash_on else R.string.flash_off)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleVideoTorch()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(GekkaDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = if (torchOn) GekkaIcons.FlashOn else GekkaIcons.FlashOff,
                            contentDescription = stringResource(R.string.cd_torch_state, torchStateText),
                            tint = if (torchOn) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                RecordingTimerPill(
                    elapsedSeconds = video.recordingSeconds,
                    isPaused = video.isVideoPaused,
                    isMuted = !video.isRecordingVideoWithAudio
                )
            } else {
                CameraTopBar(
                    captureMode = capture.captureMode,
                    isFrontCamera = optics.activeLens == LensType.FRONT,
                    hasBackFlashUnit = optics.hasBackFlashUnit,
                    photoAspectRatio = capture.photoAspectRatio,
                    videoQuality = video.videoQuality,
                    supportedVideoQualities = video.supportedVideoQualities,
                    flashMode = capture.flashMode,
                    timerOption = capture.timerOption,
                    expandedMenu = expandedTopMenu,
                    controlsEnabled = !capture.isCapturing,
                    onExpandMenu = onExpandMenu,
                    onSelectFlash = onSelectFlash,
                    onToggleVideoTorch = onToggleVideoTorch,
                    onSelectTimer = onSelectTimer,
                    onSelectPhotoRatio = onSelectPhotoRatio,
                    onSelectVideoQuality = onSelectVideoQuality,
                    onOpenSettings = onOpenSettings
                )
            }
        }

        AnimatedVisibility(visible = overlay.showStandardModeBanner, enter = fadeIn(), exit = fadeOut()) {
            StandardModeBanner(
                text = GekkaStringMapper.deviceTierBadge(deviceIdentity),
                onDismiss = onDismissStandardBanner
            )
        }

        AnimatedVisibility(
            visible = overlay.feedback != null,
            enter = fadeIn(tween(160)) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 480f)) { -it / 3 },
            exit = fadeOut(tween(160))
        ) {
            overlay.feedback?.let { fb -> FeedbackBanner(text = resolveFeedbackText(fb)) }
        }
    }
}

@Composable
private fun resolveFeedbackText(feedback: CameraFeedback): String = when (feedback) {
    CameraFeedback.PhotoSaved -> stringResource(R.string.feedback_photo_saved)
    CameraFeedback.SnapshotSaved -> stringResource(R.string.feedback_snapshot_saved)
    CameraFeedback.VideoSaved -> stringResource(R.string.feedback_video_saved)
    CameraFeedback.VideoInterruptedSaved -> stringResource(R.string.feedback_video_interrupted_saved)
    CameraFeedback.VideoMutedNoMic -> stringResource(R.string.feedback_video_muted_no_mic)
    CameraFeedback.VideoBackConfirm -> stringResource(R.string.feedback_video_back_confirm)
    CameraFeedback.VideoPauseFailed -> stringResource(R.string.feedback_video_pause_failed)
    CameraFeedback.VideoFailed -> stringResource(R.string.feedback_video_failed)
    CameraFeedback.CaptureFailed -> stringResource(R.string.feedback_capture_failed)
    CameraFeedback.CameraUnavailable -> stringResource(R.string.feedback_camera_unavailable)
    CameraFeedback.LowStorage -> stringResource(R.string.feedback_low_storage)
    CameraFeedback.DevelopQueueFull -> stringResource(R.string.feedback_develop_queue_full)
    CameraFeedback.ThermalThrottle -> stringResource(R.string.feedback_thermal_throttle)
    CameraFeedback.SceneBoostReset -> stringResource(R.string.feedback_scene_boost_reset)
    is CameraFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
}
