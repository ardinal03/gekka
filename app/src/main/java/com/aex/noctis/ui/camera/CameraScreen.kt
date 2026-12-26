package com.aex.noctis.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.engine.shader.NoctisViewfinderSurface
import com.aex.noctis.ui.camera.components.AdaptiveLensPills
import com.aex.noctis.ui.camera.components.BottomThumbBar
import com.aex.noctis.ui.camera.components.CameraPermissionGate
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.camera.components.HiddenProBar
import com.aex.noctis.ui.camera.components.ModeToggleRow
import com.aex.noctis.ui.camera.components.PresetCarousel
import com.aex.noctis.ui.camera.components.PresetTaglineBar
import com.aex.noctis.ui.camera.components.RecordingTimerPill
import com.aex.noctis.ui.camera.components.SaveCustomPresetDialog
import com.aex.noctis.ui.camera.components.SimpleTweakSheet
import com.aex.noctis.ui.camera.components.SmartHintChip
import com.aex.noctis.ui.camera.components.StandardModeBanner
import com.aex.noctis.ui.camera.components.TopMinimalBar
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.settings.SettingsSheet
import com.aex.noctis.ui.settings.SettingsViewModel
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Lean top-level Noctis Viewfinder screen coordinator.
 * - Play Store compliant: uses Android System Photo Picker (`PickVisualMedia`) with zero storage permissions.
 * - Re-checks `CAMERA` permission on `ON_RESUME` and provides Android Settings deep-link on denial.
 * - Defers video start after `RECORD_AUDIO` prompt until `ON_RESUME` finishes re-attaching GL surface.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    settingsViewModel: SettingsViewModel,
    createViewfinderSurface: (Context) -> NoctisViewfinderSurface,
    onOpenGalleryEditor: (MediaUri) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasDeniedCameraOnce by rememberSaveable { mutableStateOf(false) }
    var audioDeclinedThisSession by rememberSaveable { mutableStateOf(false) }
    var pendingVideoWithAudio by remember { mutableStateOf<Boolean?>(null) }
    var isHostResumed by remember { mutableStateOf(true) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.onCameraPermissionGranted()
        } else {
            hasDeniedCameraOnce = true
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) audioDeclinedThisSession = true
        // Wait for ON_RESUME to re-attach GL surface before starting MediaRecorder
        pendingVideoWithAudio = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onOpenGalleryEditor(MediaUri(it.toString())) }
    }

    LaunchedEffect(pendingVideoWithAudio, isHostResumed) {
        val withAudio = pendingVideoWithAudio
        if (withAudio != null && isHostResumed) {
            pendingVideoWithAudio = null
            delay(250L)
            viewModel.toggleVideoRecording(hasAudioPermission = withAudio)
        }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    // Always observe lifecycle even while CameraPermissionGate is shown so returning from Settings recovers
    val viewfinderHolder = remember { arrayOfNulls<NoctisViewfinderSurface>(1) }
    DisposableEffect(lifecycleOwner) {
        val orientationTracker = DeviceOrientationTracker(context, viewModel::onDeviceRotationChanged)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isHostResumed = true
                    val nowGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (nowGranted && !hasCameraPermission) {
                        hasCameraPermission = true
                        viewModel.onCameraPermissionGranted()
                    } else if (nowGranted) {
                        viewModel.onHostResumed()
                    }
                    if (nowGranted && orientationTracker.canDetectOrientation()) {
                        orientationTracker.enable()
                    }
                    viewfinderHolder[0]?.onHostResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isHostResumed = false
                    orientationTracker.disable()
                    viewModel.onHostPaused()
                    viewfinderHolder[0]?.onHostPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            orientationTracker.disable()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            showSettingsFallback = hasDeniedCameraOnce,
            onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    var focusIndicatorOffset by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusIndicatorOffset) {
        if (focusIndicatorOffset != null) {
            delay(900L)
            focusIndicatorOffset = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        focusIndicatorOffset = offset
                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        viewModel.onTapToFocus(nx, ny)
                    }
                }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    createViewfinderSurface(ctx).also { viewfinderHolder[0] = it }
                },
                update = { surface ->
                    surface.updateGrade(state.resolvedGrade)
                    surface.updateLut(state.activeLutData)
                }
            )

            focusIndicatorOffset?.let { pt ->
                Box(
                    modifier = Modifier
                        .offset {
                            val halfPx = 36.dp.toPx()
                            IntOffset((pt.x - halfPx).roundToInt(), (pt.y - halfPx).roundToInt())
                        }
                        .size(72.dp)
                        .border(1.5.dp, NoctisColors.AccentAmber, CircleShape)
                )
            }

            if (state.countdownSeconds > 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.countdownSeconds.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = NoctisColors.AccentAmber
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .pointerInput(Unit) { detectTapGestures { /* Consume stray top-bar taps */ } }
                .padding(horizontal = NoctisDimens.SpaceMd, vertical = NoctisDimens.SpaceXs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopMinimalBar(
                activePresetName = state.activePreset.name,
                flashMode = state.flashMode,
                timerOption = state.timerOption,
                controlsEnabled = !state.isRecordingVideo && !state.isCapturing,
                onFlashClick = viewModel::cycleFlashMode,
                onTimerClick = viewModel::cycleTimer,
                onPresetBadgeClick = viewModel::openTweakSheet,
                onSettingsClick = viewModel::openSettingsSheet
            )

            AnimatedVisibility(visible = state.isRecordingVideo, enter = fadeIn(), exit = fadeOut()) {
                Box(modifier = Modifier.padding(top = NoctisDimens.SpaceXs)) {
                    RecordingTimerPill(elapsedSeconds = state.recordingSeconds)
                }
            }

            AnimatedVisibility(visible = state.showStandardModeBanner, enter = fadeIn(), exit = fadeOut()) {
                StandardModeBanner(
                    text = NoctisStringMapper.deviceTierBadge(state.deviceIdentity),
                    onDismiss = viewModel::dismissStandardModeBanner
                )
            }

            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb -> FeedbackBanner(text = resolveFeedbackText(fb)) }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            NoctisColors.BackgroundPure.copy(alpha = 0.88f),
                            NoctisColors.BackgroundPure
                        )
                    )
                )
                .pointerInput(Unit) { detectTapGestures { /* Consume stray chrome taps */ } }
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(bottom = NoctisDimens.SpaceMd),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = state.activeHint != null, enter = fadeIn(), exit = fadeOut()) {
                state.activeHint?.let { hint ->
                    SmartHintChip(
                        hint = hint,
                        onApply = viewModel::applySmartHint,
                        onDismiss = viewModel::dismissSmartHint
                    )
                }
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))

            AnimatedVisibility(visible = state.proModeEnabled, enter = fadeIn(), exit = fadeOut()) {
                Column {
                    HiddenProBar(
                        overrides = state.proOverrides,
                        isoRange = state.isoRange,
                        shutterRangeNanos = state.shutterRangeNanos,
                        maxFocusDiopters = state.maxFocusDiopters,
                        onUpdateOverrides = viewModel::updateProOverrides
                    )
                    Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
                }
            }

            if (state.activeLens != LensType.FRONT && state.availableBackLenses.isNotEmpty()) {
                AdaptiveLensPills(
                    lenses = state.availableBackLenses,
                    activeLens = state.activeLens,
                    onSelectLens = { lens ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectLens(lens)
                    }
                )
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))

            PresetTaglineBar(
                tagline = NoctisStringMapper.presetTagline(state.activePreset),
                onOpenTweak = viewModel::openTweakSheet
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))

            PresetCarousel(
                presets = state.presets,
                activePresetId = state.activePreset.id,
                onSelectPreset = { preset ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectPreset(preset)
                },
                onToggleFavorite = viewModel::toggleFavorite
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            ModeToggleRow(
                activeMode = state.captureMode,
                enabled = !state.isRecordingVideo && !state.isCapturing,
                onSelectMode = viewModel::setCaptureMode
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            BottomThumbBar(
                captureMode = state.captureMode,
                isCapturing = (state.isCapturing && state.countdownSeconds == 0) || state.isTransitioningVideo,
                isRecordingVideo = state.isRecordingVideo,
                hasFrontCamera = state.hasFrontCamera,
                lastPhotoThumbnail = state.lastPhotoThumbnail,
                onGalleryClick = {
                    if (!state.isRecordingVideo && !state.isCapturing) {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                },
                onShutterClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (state.captureMode == CaptureMode.PHOTO) {
                        viewModel.onPhotoShutterClicked()
                    } else if (state.isRecordingVideo) {
                        viewModel.toggleVideoRecording(hasAudioPermission = false)
                    } else {
                        val hasAudio = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio || audioDeclinedThisSession) {
                            viewModel.toggleVideoRecording(hasAudioPermission = hasAudio)
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                onFlipClick = viewModel::flipCamera
            )
        }
    }

    if (state.isTweakSheetOpen) {
        SimpleTweakSheet(
            presetName = state.activePreset.name,
            tweak = state.tweak,
            onUpdateTweak = viewModel::updateTweak,
            onReset = viewModel::resetTweak,
            onSaveNewPresetClick = viewModel::openSavePresetDialog,
            onDismiss = viewModel::closeTweakSheet
        )
    }

    if (state.isSavePresetDialogOpen) {
        SaveCustomPresetDialog(
            onConfirm = viewModel::confirmSaveCustomPreset,
            onDismiss = viewModel::closeSavePresetDialog
        )
    }

    if (state.isSettingsSheetOpen) {
        SettingsSheet(
            viewModel = settingsViewModel,
            onDismiss = viewModel::closeSettingsSheet
        )
    }
}

@Composable
private fun resolveFeedbackText(feedback: CameraFeedback): String = when (feedback) {
    CameraFeedback.PhotoSaved -> stringResource(R.string.feedback_photo_saved)
    CameraFeedback.VideoSaved -> stringResource(R.string.feedback_video_saved)
    CameraFeedback.VideoFailed -> stringResource(R.string.feedback_video_failed)
    CameraFeedback.CaptureFailed -> stringResource(R.string.feedback_capture_failed)
    is CameraFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
}
