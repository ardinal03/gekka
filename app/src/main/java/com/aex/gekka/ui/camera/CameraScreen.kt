package com.aex.gekka.ui.camera

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aex.gekka.R
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.engine.shader.GekkaViewfinderSurface
import com.aex.gekka.ui.camera.components.AdaptiveLensPills
import com.aex.gekka.ui.camera.components.BottomLookAndMenuRow
import com.aex.gekka.ui.camera.components.BottomModeRow
import com.aex.gekka.ui.camera.components.BottomThumbBar
import com.aex.gekka.ui.camera.components.CameraPermissionGate
import com.aex.gekka.ui.camera.components.CameraTopBar
import com.aex.gekka.ui.camera.components.TopBarMenu
import com.aex.gekka.ui.camera.components.DateStampOverlayPreview
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.camera.components.HiddenProBar
import com.aex.gekka.ui.camera.components.LookDrawer
import com.aex.gekka.ui.camera.components.ProControlTab
import com.aex.gekka.ui.camera.components.QuickControlTray
import com.aex.gekka.ui.camera.components.RecordingTimerPill
import com.aex.gekka.ui.camera.components.SaveCustomPresetDialog
import com.aex.gekka.ui.camera.components.SelfieScreenFlashOverlay
import com.aex.gekka.ui.camera.components.SimpleTweakSheet
import com.aex.gekka.ui.camera.components.suggestLocalizedPresetName
import com.aex.gekka.ui.camera.components.SmartHintChip
import com.aex.gekka.ui.camera.components.StandardModeBanner
import com.aex.gekka.ui.camera.components.ViewfinderHudOverlays
import com.aex.gekka.ui.camera.components.detectViewfinderGestures
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.settings.SettingsSheet
import com.aex.gekka.ui.settings.SettingsViewModel
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.rememberGekkaHaptics
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class BottomDeckPanel {
    IDLE,
    FLYING_MENU,
    FILTER_STUDIO
}

/**
 * Editorial Ultra-Airy Zero-Pill Camera Screen (Hasselblad/Leica × One UI 7 × Pixel 9 Pro):
 * - Zero pills, zero floating borders, 100% background-free Zoom Rail & floating HUDs.
 * - Ultra-whisper bottom scrim in Idle (`0% -> 45%`, smoothly deepening to `82%` when panels open)
 *   so the live viewfinder breathes edge-to-edge while preserving 0px Shutter shift.
 * - Kinetic micro-animations: shutter exposure curtain pulse, spring focus lock reticle,
 *   180° flip camera spin, spring panel float-in, and smooth video shutter morph.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    settingsViewModel: SettingsViewModel,
    createViewfinderSurface: (Context) -> GekkaViewfinderSurface,
    onOpenGalleryEditor: (MediaUri) -> Unit,
    onGalleryThumbBoundsChanged: (left: Float, top: Float, right: Float, bottom: Float) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val gekkaHaptics = rememberGekkaHaptics()
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(PermissionStateHelper.isGranted(context, Manifest.permission.CAMERA))
    }
    var hasAudioPermission by remember {
        mutableStateOf(PermissionStateHelper.isGranted(context, Manifest.permission.RECORD_AUDIO))
    }
    var hasDeniedCameraOnce by rememberSaveable {
        mutableStateOf(
            !hasCameraPermission && PermissionStateHelper.wasRequested(context, Manifest.permission.CAMERA)
        )
    }
    var isCameraPermanentlyDenied by remember {
        mutableStateOf(PermissionStateHelper.isPermanentlyDenied(context, Manifest.permission.CAMERA))
    }
    var audioDeclinedThisSession by rememberSaveable { mutableStateOf(false) }
    var pendingVideoWithAudio by remember { mutableStateOf<Boolean?>(null) }
    var isHostResumed by remember { mutableStateOf(true) }
    var lastBackDuringRecMs by remember { mutableLongStateOf(0L) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            isCameraPermanentlyDenied = false
            viewModel.onCameraPermissionGranted()
        } else {
            hasDeniedCameraOnce = true
            isCameraPermanentlyDenied = PermissionStateHelper.isPermanentlyDenied(
                context,
                Manifest.permission.CAMERA
            )
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (!granted) audioDeclinedThisSession = true
        pendingVideoWithAudio = granted
    }

    val micTogglePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            audioDeclinedThisSession = false
            viewModel.setRecordVideoAudio(true)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onOpenGalleryEditor(MediaUri(it.toString())) }
    }

    val triggerPrimaryShutter = {
        if (state.countdownSeconds > 0) {
            gekkaHaptics.dialTick()
            viewModel.cancelCountdown()
        } else if (state.isTransitioningVideo || state.isCapturing) {
            // Ignore duplicate taps while capture or video transition is already in flight
        } else if (state.captureMode == CaptureMode.PHOTO) {
            gekkaHaptics.shutterPress()
            viewModel.onPhotoShutterClicked()
        } else if (state.isRecordingVideo) {
            gekkaHaptics.videoStop()
            viewModel.toggleVideoRecording(hasAudioPermission = false)
        } else {
            gekkaHaptics.shutterPress()
            if (!state.recordVideoAudio) {
                viewModel.toggleVideoRecording(hasAudioPermission = false)
            } else {
                val hasAudio = PermissionStateHelper.isGranted(context, Manifest.permission.RECORD_AUDIO)
                hasAudioPermission = hasAudio
                val permanentlyDenied = PermissionStateHelper.isPermanentlyDenied(
                    context,
                    Manifest.permission.RECORD_AUDIO
                )
                if (hasAudio || audioDeclinedThisSession || permanentlyDenied) {
                    viewModel.toggleVideoRecording(hasAudioPermission = hasAudio)
                } else {
                    PermissionStateHelper.markRequested(context, Manifest.permission.RECORD_AUDIO)
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        Unit
    }
    val latestTriggerPrimaryShutter by rememberUpdatedState(triggerPrimaryShutter)

    LaunchedEffect(state.countdownSeconds) {
        if (state.countdownSeconds > 0) {
            gekkaHaptics.dialTick()
        }
    }

    LaunchedEffect(state.volumeShutterEventSeq) {
        if (state.volumeShutterEventSeq > 0L && hasCameraPermission) {
            latestTriggerPrimaryShutter()
        }
    }

    LaunchedEffect(pendingVideoWithAudio, isHostResumed) {
        val withAudio = pendingVideoWithAudio
        if (withAudio != null && isHostResumed) {
            pendingVideoWithAudio = null
            if (hasCameraPermission && state.captureMode == CaptureMode.VIDEO) {
                delay(250L)
                if (hasCameraPermission && state.captureMode == CaptureMode.VIDEO) {
                    viewModel.toggleVideoRecording(hasAudioPermission = withAudio)
                }
            }
        }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(state.presetSwipeBannerName, state.presetSwipeBannerId) {
        if (state.presetSwipeBannerName != null) {
            delay(2_000L)
            viewModel.clearPresetSwipeBanner()
        }
    }

    // Subtle Leica optical shutter curtain flash on photo capture or live video snapshot
    val shutterCurtainAlpha = remember { Animatable(0f) }
    LaunchedEffect(state.isCapturing, state.countdownSeconds, state.isTakingVideoSnapshot) {
        val triggerPhotoCurtain = state.isCapturing && state.countdownSeconds == 0 && state.captureMode == CaptureMode.PHOTO
        if (triggerPhotoCurtain || state.isTakingVideoSnapshot) {
            shutterCurtainAlpha.snapTo(if (state.isTakingVideoSnapshot) 0.28f else 0.38f)
            shutterCurtainAlpha.animateTo(0f, animationSpec = tween(durationMillis = 170))
        }
    }

    val viewfinderHolder = remember { arrayOfNulls<GekkaViewfinderSurface>(1) }
    DisposableEffect(lifecycleOwner) {
        val orientationTracker = DeviceOrientationTracker(context, viewModel::onDeviceRotationChanged)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewfinderHolder[0]?.onHostStart()
                }
                Lifecycle.Event.ON_RESUME -> {
                    isHostResumed = true
                    val nowGranted = PermissionStateHelper.isGranted(context, Manifest.permission.CAMERA)
                    hasAudioPermission = PermissionStateHelper.isGranted(context, Manifest.permission.RECORD_AUDIO)
                    if (hasAudioPermission) {
                        audioDeclinedThisSession = false
                    }
                    if (nowGranted && !hasCameraPermission) {
                        hasCameraPermission = true
                        isCameraPermanentlyDenied = false
                        viewModel.onCameraPermissionGranted()
                        viewModel.onHostResumed()
                    } else if (!nowGranted && hasCameraPermission) {
                        hasCameraPermission = false
                        hasDeniedCameraOnce = true
                        isCameraPermanentlyDenied = PermissionStateHelper.isPermanentlyDenied(
                            context,
                            Manifest.permission.CAMERA
                        )
                    } else if (nowGranted) {
                        viewModel.onHostResumed()
                    } else {
                        isCameraPermanentlyDenied = PermissionStateHelper.isPermanentlyDenied(
                            context,
                            Manifest.permission.CAMERA
                        )
                    }
                    if (nowGranted && orientationTracker.canDetectOrientation()) {
                        orientationTracker.reset()
                        viewModel.onDeviceRotationChanged(0)
                        orientationTracker.enable()
                    }
                    if (nowGranted) {
                        viewfinderHolder[0]?.onHostResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isHostResumed = false
                    orientationTracker.disable()
                    viewModel.onHostPaused()
                    viewfinderHolder[0]?.onHostPause()
                }
                Lifecycle.Event.ON_STOP -> {
                    viewfinderHolder[0]?.onHostStop()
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
            isPermanentlyDenied = isCameraPermanentlyDenied,
            onRequestPermission = {
                PermissionStateHelper.markRequested(context, Manifest.permission.CAMERA)
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onOpenSettings = { PermissionStateHelper.openAppSettings(context) }
        )
        return
    }

    var focusIndicatorOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTapSeq by remember { mutableLongStateOf(0L) }
    var focusActivitySeq by remember { mutableLongStateOf(0L) }
    var isDraggingEv by remember { mutableStateOf(false) }
    var evDragContinuousValue by remember { mutableStateOf<Float?>(null) }
    var isPinchingZoom by remember { mutableStateOf(false) }
    var activeProTab by remember { mutableStateOf<ProControlTab?>(null) }
    var expandedTopMenu by remember { mutableStateOf<TopBarMenu?>(null) }

    LaunchedEffect(state.proModeEnabled, state.isLookDrawerOpen, state.isQuickTrayOpen) {
        if (!state.proModeEnabled || state.isLookDrawerOpen || state.isQuickTrayOpen) {
            activeProTab = null
        }
    }

    // 1-shot raw GPU snapshot when LookDrawer opens or active lens changes while open
    LaunchedEffect(state.isLookDrawerOpen, state.activeLens) {
        if (state.isLookDrawerOpen) {
            viewfinderHolder[0]?.captureRawPreviewSnapshot { rawSnapshot ->
                viewModel.onLookDrawerSnapshotCaptured(rawSnapshot)
            }
        }
    }

    LaunchedEffect(
        state.isLookDrawerOpen,
        state.isQuickTrayOpen,
        state.isSettingsSheetOpen,
        state.isRecordingVideo,
        state.captureMode
    ) {
        expandedTopMenu = null
    }

    LaunchedEffect(expandedTopMenu) {
        if (expandedTopMenu != null) {
            delay(4_500L)
            expandedTopMenu = null
        }
    }

    // Clean system Back dismissal for inline drawers, TopBar morph menu, Pro slider, countdown, or active REC
    BackHandler(
        enabled = !state.isSettingsSheetOpen &&
            !state.isTweakSheetOpen &&
            !state.isSavePresetDialogOpen &&
            (expandedTopMenu != null ||
                state.isLookDrawerOpen ||
                state.isQuickTrayOpen ||
                activeProTab != null ||
                state.countdownSeconds > 0 ||
                state.isRecordingVideo)
    ) {
        when {
            expandedTopMenu != null -> expandedTopMenu = null
            activeProTab != null -> activeProTab = null
            state.isLookDrawerOpen -> viewModel.closeLookDrawer()
            state.isQuickTrayOpen -> viewModel.closeQuickTray()
            state.countdownSeconds > 0 -> {
                gekkaHaptics.dialTick()
                viewModel.cancelCountdown()
            }
            state.isRecordingVideo -> {
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastBackDuringRecMs <= 2_000L) {
                    lastBackDuringRecMs = 0L
                    gekkaHaptics.videoStop()
                    viewModel.toggleVideoRecording(hasAudioPermission = false)
                } else {
                    lastBackDuringRecMs = nowMs
                    gekkaHaptics.dialTick()
                    viewModel.showFeedback(CameraFeedback.VideoBackConfirm)
                }
            }
        }
    }

    LaunchedEffect(focusIndicatorOffset, focusActivitySeq, isDraggingEv, state.isAeAfLocked) {
        if (focusIndicatorOffset != null && !isDraggingEv && !state.isAeAfLocked) {
            delay(3_000L)
            focusIndicatorOffset = null
            evDragContinuousValue = null
        }
    }

    val currentEvOffset by rememberUpdatedState(state.exposureOffset)
    val currentBaselineEv by rememberUpdatedState(state.baselineExposureOffset)
    val currentEvRange by rememberUpdatedState(state.evRange)
    val isAnyOverlayOpen by rememberUpdatedState(
        expandedTopMenu != null || state.isQuickTrayOpen || state.isLookDrawerOpen || activeProTab != null
    )
    val isPhotoMode = state.captureMode == CaptureMode.PHOTO
    val isFramedMatte = isPhotoMode && (
        state.photoAspectRatio == PhotoAspectRatio.RATIO_3_4 ||
            state.photoAspectRatio == PhotoAspectRatio.RATIO_2_3 ||
            state.photoAspectRatio == PhotoAspectRatio.RATIO_1_1
        )

    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableFloatStateOf(0f) }
    var rootHeightPx by remember { mutableFloatStateOf(0f) }

    val statusTopDp = with(density) {
        maxOf(
            WindowInsets.statusBars.getTop(density),
            WindowInsets.displayCutout.getTop(density)
        ).toDp()
    }
    val navBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }

    val fullScreenAspect = if (rootWidthPx > 0f && rootHeightPx > 0f) {
        (rootWidthPx / rootHeightPx).coerceIn(0.35f, 1.5f)
    } else {
        9f / 19.5f
    }
    LaunchedEffect(fullScreenAspect) {
        viewModel.updateFullAspectRatio(fullScreenAspect)
    }
    val resolvedTargetAspect = when {
        !isPhotoMode -> fullScreenAspect
        state.photoAspectRatio == PhotoAspectRatio.RATIO_3_4 -> 3f / 4f
        state.photoAspectRatio == PhotoAspectRatio.RATIO_2_3 -> 2f / 3f
        state.photoAspectRatio == PhotoAspectRatio.RATIO_1_1 -> 1f
        state.photoAspectRatio == PhotoAspectRatio.RATIO_9_16 -> 9f / 16f
        else -> fullScreenAspect
    }
    val animatedAspect by animateFloatAsState(
        targetValue = resolvedTargetAspect,
        animationSpec = tween(220),
        label = "vf_aspect"
    )

    // Fold real window insets into animated padding & guard compact multi-window heights
    val rootHeightDp = with(density) { rootHeightPx.toDp() }
    val safeBottomFramedPad = if (rootHeightDp > 0.dp) {
        (navBottomDp + 220.dp).coerceAtMost((rootHeightDp * 0.34f).coerceAtLeast(120.dp))
    } else {
        navBottomDp + 220.dp
    }
    val animatedVfTopPad by animateDpAsState(
        targetValue = if (isFramedMatte) statusTopDp + 48.dp else 0.dp,
        animationSpec = tween(220),
        label = "vf_top_pad"
    )
    val animatedVfBottomPad by animateDpAsState(
        targetValue = if (isFramedMatte) safeBottomFramedPad else 0.dp,
        animationSpec = tween(220),
        label = "vf_bottom_pad"
    )

    val hasFilmFxOverride = state.opticalFx.grain != state.activePreset.defaultOpticalFx.grain ||
        state.opticalFx.glowEnabled != state.activePreset.defaultOpticalFx.glowEnabled ||
        (isPhotoMode && state.opticalFx.dateStampEnabled)

    val hasActiveQuickOverrides = state.gridEnabled ||
        (isPhotoMode && state.activeSceneBoost != PhotoSceneBoost.STANDARD) ||
        (isPhotoMode && state.signatureFrame.enabled) ||
        (!isPhotoMode && (!state.recordVideoAudio || !hasAudioPermission)) ||
        hasFilmFxOverride

    val activeBottomPanel = when {
        state.isLookDrawerOpen && !state.isTweakSheetOpen -> BottomDeckPanel.FILTER_STUDIO
        state.isQuickTrayOpen && !state.isRecordingVideo && !state.isTweakSheetOpen -> BottomDeckPanel.FLYING_MENU
        else -> BottomDeckPanel.IDLE
    }

    val isPanelElevated = activeBottomPanel != BottomDeckPanel.IDLE || state.proModeEnabled
    val bottomScrimMaxAlpha by animateFloatAsState(
        targetValue = if (isPanelElevated) 0.82f else 0.45f,
        animationSpec = tween(240),
        label = "bottom_scrim_max"
    )
    val bottomScrimMidAlpha by animateFloatAsState(
        targetValue = if (isPanelElevated) 0.56f else 0.18f,
        animationSpec = tween(240),
        label = "bottom_scrim_mid"
    )
    val bottomScrimTopAlpha by animateFloatAsState(
        targetValue = if (isPanelElevated) 0.24f else 0.0f,
        animationSpec = tween(240),
        label = "bottom_scrim_top"
    )

    val ultraWhisperTopVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to GekkaColors.BackgroundPure.copy(alpha = 0.58f),
                0.45f to GekkaColors.BackgroundPure.copy(alpha = 0.30f),
                0.78f to GekkaColors.BackgroundPure.copy(alpha = 0.10f),
                1.0f to Color.Transparent
            )
        )
    }
    val solidBlackVeil = remember {
        Brush.verticalGradient(listOf(GekkaColors.BackgroundPure, GekkaColors.BackgroundPure))
    }
    val dynamicBottomVeil = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color.Transparent,
            0.26f to GekkaColors.BackgroundPure.copy(alpha = bottomScrimTopAlpha),
            0.58f to GekkaColors.BackgroundPure.copy(alpha = bottomScrimMidAlpha),
            1.0f to GekkaColors.BackgroundPure.copy(alpha = bottomScrimMaxAlpha)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
            .pointerInput(Unit) {
                detectTapGestures {
                    if (isAnyOverlayOpen) {
                        expandedTopMenu = null
                        activeProTab = null
                        viewModel.closeQuickTray()
                        viewModel.closeLookDrawer()
                    }
                }
            }
            .onGloballyPositioned { coords ->
                rootOrigin = coords.positionInRoot()
                rootWidthPx = coords.size.width.toFloat()
                rootHeightPx = coords.size.height.toFloat()
            }
    ) {
        // Fixed full-screen GLSurfaceView: NEVER resizes across mode/ratio/drawer/modal changes
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                createViewfinderSurface(ctx).also { surface ->
                    surface.setOnFlipSettledListener { viewModel.onCameraFlipSettled() }
                    viewfinderHolder[0] = surface
                    if (isHostResumed) {
                        surface.onHostResume()
                    }
                }
            },
            update = { surface ->
                surface.updateGradeAndLut(state.resolvedGrade, state.activeLutData)
                surface.updatePowerPolicy(state.powerPolicy)
                surface.updateMirrorFrontCamera(state.mirrorFrontCamera)
            },
            onRelease = {
                viewfinderHolder[0] = null
            }
        )

        // Seamless 0dp-edge framing box synced pixel-for-pixel to GPU glViewport
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = animatedVfTopPad, bottom = animatedVfBottomPad),
            contentAlignment = Alignment.Center
        ) {
            val matchHeightFirst = maxWidth / animatedAspect > maxHeight
            Box(
                modifier = Modifier
                    .aspectRatio(animatedAspect, matchHeightConstraintsFirst = matchHeightFirst)
                    .onGloballyPositioned { coords ->
                        val rel = coords.positionInRoot() - rootOrigin
                        viewfinderHolder[0]?.updateFramingRect(
                            leftPx = rel.x.roundToInt(),
                            topPx = rel.y.roundToInt(),
                            widthPx = coords.size.width,
                            heightPx = coords.size.height
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectViewfinderGestures(
                                isFocusReticleActive = { focusIndicatorOffset != null },
                                isOverlayOpen = { isAnyOverlayOpen },
                                onSwipeDownDismissOverlay = {
                                    expandedTopMenu = null
                                    activeProTab = null
                                    viewModel.closeQuickTray()
                                    viewModel.closeLookDrawer()
                                },
                                onTapFocus = { offset, boxSize ->
                                    if (isAnyOverlayOpen) {
                                        expandedTopMenu = null
                                        activeProTab = null
                                        viewModel.closeQuickTray()
                                        viewModel.closeLookDrawer()
                                        return@detectViewfinderGestures
                                    }
                                    focusIndicatorOffset = offset
                                    focusTapSeq++
                                    focusActivitySeq++
                                    evDragContinuousValue = null
                                    val nx = (offset.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (offset.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    viewModel.onTapToFocus(nx, ny, boxSize.width, boxSize.height)
                                },
                                onLongPressLock = { offset, boxSize ->
                                    if (isAnyOverlayOpen) return@detectViewfinderGestures
                                    val nx = (offset.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (offset.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    if (viewModel.onLongPressLockAeAf(nx, ny, boxSize.width, boxSize.height)) {
                                        gekkaHaptics.horizonSnap()
                                        focusIndicatorOffset = offset
                                        focusTapSeq++
                                        focusActivitySeq++
                                        evDragContinuousValue = null
                                    }
                                },
                                onPinchStart = {
                                    isPinchingZoom = true
                                },
                                onPinchZoom = { zoomFactor ->
                                    viewModel.onPinchZoomBy(zoomFactor)
                                },
                                onPinchEnd = { isPinchingZoom = false },
                                onEvDragStart = {
                                    isDraggingEv = true
                                    evDragContinuousValue = currentEvOffset.toFloat()
                                    focusActivitySeq++
                                    viewModel.setAeLockSuspendedForEvDrag(true)
                                },
                                onEvDragDeltaPx = { dy ->
                                    val range = currentEvRange
                                    val span = (range.last - range.first).coerceAtLeast(1).toFloat()
                                    val fullDragPx = 210.dp.toPx()
                                    val base = evDragContinuousValue ?: currentEvOffset.toFloat()
                                    val nextContinuous = (base - (dy / fullDragPx) * span)
                                        .coerceIn(range.first.toFloat(), range.last.toFloat())
                                    evDragContinuousValue = nextContinuous
                                    val nextStep = nextContinuous.roundToInt().coerceIn(range)
                                    if (nextStep != currentEvOffset) {
                                        if (nextStep == currentBaselineEv) {
                                            gekkaHaptics.horizonSnap()
                                        } else {
                                            gekkaHaptics.dialTick()
                                        }
                                        viewModel.setExposureOffsetSteps(nextStep)
                                    }
                                },
                                onEvDragEnd = {
                                    isDraggingEv = false
                                    evDragContinuousValue = null
                                    focusActivitySeq++
                                    viewModel.setAeLockSuspendedForEvDrag(false)
                                },
                                onHorizontalSwipe = { dir ->
                                    gekkaHaptics.presetDetent()
                                    viewModel.cyclePresetBySwipe(dir)
                                },
                                onVerticalSwipeFlip = {
                                    if (viewModel.flipCamera()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        focusIndicatorOffset = null
                                        viewfinderHolder[0]?.triggerCameraFlipAnimation()
                                    }
                                }
                            )
                        }
                )

                // Tactile Leica optical shutter curtain flash overlay
                if (shutterCurtainAlpha.value > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = shutterCurtainAlpha.value))
                    )
                }

                val evSpan = (state.evRange.last - state.evRange.first).coerceAtLeast(1).toFloat()
                val continuousEvFraction = evDragContinuousValue?.let { v ->
                    ((v - state.evRange.first) / evSpan).coerceIn(0f, 1f)
                }
                val bottomHudInsetDp = if (isFramedMatte) 0.dp else safeBottomFramedPad
                ViewfinderHudOverlays(
                    gridEnabled = state.gridEnabled,
                    isHostResumed = isHostResumed,
                    focusIndicatorOffset = focusIndicatorOffset,
                    focusTapSeq = focusTapSeq,
                    isAeAfLocked = state.isAeAfLocked,
                    isDraggingEv = isDraggingEv,
                    continuousEvFraction = continuousEvFraction,
                    exposureOffset = state.exposureOffset,
                    baselineExposureOffset = state.baselineExposureOffset,
                    evRange = state.evRange,
                    isPinchingZoom = isPinchingZoom,
                    currentZoomRatio = state.currentZoomRatio,
                    presetSwipeBannerName = state.presetSwipeBannerName,
                    presetSwipeTagline = GekkaStringMapper.presetTagline(state.activePreset),
                    topBannerInsetDp = if (isFramedMatte) 24.dp else statusTopDp + 64.dp,
                    bottomHudInsetDp = bottomHudInsetDp,
                    countdownSeconds = state.countdownSeconds
                )

                // Retro Date Stamp live preview (Photo mode Idle or LookDrawer so toggling is immediately visible)
                if (isPhotoMode &&
                    state.opticalFx.dateStampEnabled &&
                    activeBottomPanel != BottomDeckPanel.FLYING_MENU
                ) {
                    val liveDateText = remember(state.opticalFx.dateStampEnabled) {
                        DateStampFormatter.format()
                    }
                    DateStampOverlayPreview(
                        dateStampText = liveDateText,
                        deviceRotationDegrees = state.deviceRotationDegrees,
                        bottomInsetDp = bottomHudInsetDp
                    )
                }

                // 100% Background-Free Floating Smart Hint at top edge of viewfinder (swipe-to-dismiss)
                val showSmartHint = state.activeHint != null &&
                    state.feedback == null &&
                    !state.showStandardModeBanner &&
                    state.presetSwipeBannerName == null &&
                    !state.isTweakSheetOpen &&
                    !state.isSettingsSheetOpen &&
                    (activeBottomPanel == BottomDeckPanel.IDLE ||
                        (activeBottomPanel == BottomDeckPanel.FILTER_STUDIO &&
                            state.activeHint?.action == SmartHintAction.EnableFlash))
                AnimatedVisibility(
                    visible = showSmartHint,
                    enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 480f)) { -it / 3 },
                    exit = fadeOut(tween(130)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isFramedMatte) 12.dp else statusTopDp + 56.dp)
                ) {
                    state.activeHint?.let { hint ->
                        SmartHintChip(
                            hint = hint,
                            onApply = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.applySmartHint()
                            },
                            onDismiss = viewModel::dismissSmartHint
                        )
                    }
                }

                // 1-Time Gentle Beginner Whisper ("Swipe left/right to switch looks") — zero modal popup
                val showSwipeWhisper = state.showSwipeWhisper &&
                    !showSmartHint &&
                    state.presetSwipeBannerName == null &&
                    !state.isRecordingVideo &&
                    activeBottomPanel == BottomDeckPanel.IDLE &&
                    !state.isTweakSheetOpen &&
                    !state.isSettingsSheetOpen
                LaunchedEffect(showSwipeWhisper) {
                    if (showSwipeWhisper) {
                        delay(5_500L)
                        viewModel.dismissSwipeWhisper()
                    }
                }
                AnimatedVisibility(
                    visible = showSwipeWhisper,
                    enter = fadeIn(tween(260)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomHudInsetDp + 16.dp, start = 24.dp, end = 24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.whisper_swipe_presets),
                        style = MaterialTheme.typography.labelMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.92f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 10f
                            )
                        ),
                        color = GekkaColors.TextPrimary.copy(alpha = 0.88f)
                    )
                }
            }
        }

        // 100% Background-Free Right-Center Vertical Zoom Rail (`10x` top -> `0.6x` bottom)
        AnimatedVisibility(
            visible = state.activeLens != LensType.FRONT &&
                state.availableBackLenses.isNotEmpty() &&
                activeBottomPanel == BottomDeckPanel.IDLE &&
                !state.isTweakSheetOpen &&
                !state.isSettingsSheetOpen,
            enter = fadeIn(tween(180)) + slideInHorizontally(spring(dampingRatio = 0.78f, stiffness = 460f)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { it / 3 },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 24.dp)
        ) {
            AdaptiveLensPills(
                lenses = state.availableBackLenses,
                activeLens = state.activeLens,
                currentZoomRatio = state.currentZoomRatio,
                minZoomRatio = state.minZoomRatio,
                maxZoomRatio = state.maxZoomRatio,
                onSelectLens = { lens ->
                    focusIndicatorOffset = null
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.selectLens(lens)
                },
                onZoomRatioChange = { nextZoom ->
                    viewModel.setAbsoluteZoomRatio(nextZoom)
                }
            )
        }

        // Fixed-height 48dp Clean Beginner Top Bar (`Flash` · `Timer` · `Rasio`/`Kualitas` · `Setelan`)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(if (isFramedMatte) solidBlackVeil else ultraWhisperTopVeil)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                if (state.isRecordingVideo) {
                    if (state.activeLens != LensType.FRONT && state.hasBackFlashUnit) {
                        val torchOn = state.flashMode == FlashMode.ON
                        val torchStateText = stringResource(if (torchOn) R.string.flash_on else R.string.flash_off)
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleVideoTorch()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(GekkaDimens.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = if (torchOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                contentDescription = stringResource(R.string.cd_torch_state, torchStateText),
                                tint = if (torchOn) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    RecordingTimerPill(
                        elapsedSeconds = state.recordingSeconds,
                        isPaused = state.isVideoPaused,
                        isMuted = !state.isRecordingVideoWithAudio
                    )
                } else {
                    CameraTopBar(
                        captureMode = state.captureMode,
                        isFrontCamera = state.activeLens == LensType.FRONT,
                        hasBackFlashUnit = state.hasBackFlashUnit,
                        photoAspectRatio = state.photoAspectRatio,
                        videoQuality = state.videoQuality,
                        supportedVideoQualities = state.supportedVideoQualities,
                        flashMode = state.flashMode,
                        timerOption = state.timerOption,
                        expandedMenu = expandedTopMenu,
                        controlsEnabled = !state.isCapturing,
                        onExpandMenu = { expandedTopMenu = it },
                        onSelectFlash = viewModel::setFlashMode,
                        onToggleVideoTorch = viewModel::toggleVideoTorch,
                        onSelectTimer = viewModel::setTimerOption,
                        onSelectPhotoRatio = viewModel::setPhotoAspectRatio,
                        onSelectVideoQuality = viewModel::setVideoQuality,
                        onOpenSettings = {
                            expandedTopMenu = null
                            viewModel.closeQuickTray()
                            viewModel.closeLookDrawer()
                            viewModel.openSettingsSheet()
                        }
                    )
                }
            }

            AnimatedVisibility(visible = state.showStandardModeBanner, enter = fadeIn(), exit = fadeOut()) {
                StandardModeBanner(
                    text = GekkaStringMapper.deviceTierBadge(state.deviceIdentity),
                    onDismiss = viewModel::dismissStandardModeBanner
                )
            }

            AnimatedVisibility(
                visible = state.feedback != null,
                enter = fadeIn(tween(160)) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 480f)) { -it / 3 },
                exit = fadeOut(tween(160))
            ) {
                state.feedback?.let { fb -> FeedbackBanner(text = resolveFeedbackText(fb)) }
            }
        }

        // Ultra-Airy Zero-Pill Bottom Deck (0px Shutter shift & zero solid-black snap on 3:4 / 1:1):
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(dynamicBottomVeil)
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (isAnyOverlayOpen) {
                            expandedTopMenu = null
                            activeProTab = null
                            viewModel.closeQuickTray()
                            viewModel.closeLookDrawer()
                        }
                    }
                }
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(top = 18.dp, bottom = GekkaDimens.SpaceSm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedContent(
                targetState = activeBottomPanel,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 520f)) { it / 7 })
                        .togetherWith(fadeOut(tween(110)))
                },
                contentAlignment = Alignment.BottomCenter,
                label = "bottom_deck_panel"
            ) { panel ->
                when (panel) {
                    BottomDeckPanel.FLYING_MENU -> {
                        QuickControlTray(
                            captureMode = state.captureMode,
                            gridEnabled = state.gridEnabled,
                            signatureFrame = state.signatureFrame,
                            sceneBoost = state.activeSceneBoost,
                            availableSceneBoosts = state.availableSceneBoosts,
                            opticalFx = state.opticalFx,
                            recordVideoAudio = state.recordVideoAudio,
                            hasAudioPermission = hasAudioPermission,
                            onToggleGrid = viewModel::toggleGrid,
                            onToggleVideoAudio = {
                                if (hasAudioPermission) {
                                    viewModel.toggleVideoAudio()
                                } else if (PermissionStateHelper.isPermanentlyDenied(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    )
                                ) {
                                    PermissionStateHelper.openAppSettings(context)
                                } else {
                                    PermissionStateHelper.markRequested(context, Manifest.permission.RECORD_AUDIO)
                                    micTogglePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onCycleSceneBoost = viewModel::cycleSceneBoost,
                            onCycleSignatureFrame = viewModel::cycleSignatureFrameQuick,
                            onToggleDateStamp = viewModel::toggleDateStampQuick,
                            onCycleGrain = viewModel::cycleGrainLevel,
                            onToggleGlow = viewModel::toggleGlow,
                            onClose = viewModel::closeQuickTray
                        )
                    }

                    BottomDeckPanel.FILTER_STUDIO -> {
                        LookDrawer(
                            presets = state.presets,
                            activePresetId = state.activePreset.id,
                            activeTab = state.activePresetTab,
                            tweak = state.tweak,
                            onSelectTab = { tab ->
                                gekkaHaptics.dialTick()
                                viewModel.selectPresetTab(tab)
                            },
                            onSelectPreset = { preset ->
                                gekkaHaptics.presetDetent()
                                viewModel.selectPreset(preset)
                            },
                            onIntensityChange = { next -> viewModel.updateTweak { it.copy(intensity = next) } },
                            onOpenTweakSheet = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.openTweakSheet()
                            },
                            onClose = viewModel::closeLookDrawer,
                            previewThumbnails = state.presetThumbnails
                        )
                    }

                    BottomDeckPanel.IDLE -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (state.proModeEnabled) {
                                HiddenProBar(
                                    overrides = state.proOverrides,
                                    activeTab = activeProTab,
                                    isoRange = state.isoRange,
                                    shutterRangeNanos = state.shutterRangeNanos,
                                    maxFocusDiopters = state.maxFocusDiopters,
                                    onSelectTab = { activeProTab = it },
                                    onUpdateOverrides = viewModel::updateProOverrides
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            BottomLookAndMenuRow(
                                activePresetName = state.activePreset.name,
                                isLookDrawerOpen = false,
                                isQuickTrayOpen = false,
                                hasActiveQuickOverrides = hasActiveQuickOverrides,
                                quickMenuEnabled = !state.isRecordingVideo && !state.isCapturing,
                                onToggleLookDrawer = viewModel::toggleLookDrawer,
                                onToggleQuickTray = viewModel::toggleQuickTray
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Immovable Primary Shutter Row
            BottomThumbBar(
                captureMode = state.captureMode,
                isCapturing = (state.isCapturing && state.countdownSeconds == 0) || state.isTransitioningVideo,
                isCountdownActive = state.countdownSeconds > 0,
                isRecordingVideo = state.isRecordingVideo,
                isVideoPaused = state.isVideoPaused,
                isFlippingCameraWhilePaused = state.isFlippingCameraWhilePaused,
                isTakingVideoSnapshot = state.isTakingVideoSnapshot,
                hasFrontCamera = state.hasFrontCamera,
                lastPhotoThumbnail = state.lastPhotoThumbnail,
                pendingDevelopCount = state.pendingDevelopCount,
                onGalleryClick = {
                    if (!state.isRecordingVideo && !state.isCapturing) {
                        val latestUri = state.lastSavedUri
                        if (latestUri != null) {
                            onOpenGalleryEditor(latestUri)
                        } else if (state.pendingDevelopCount == 0) {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                    }
                },
                onGalleryLongClick = {
                    if (!state.isRecordingVideo && !state.isCapturing) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }
                },
                onGalleryThumbBoundsChanged = onGalleryThumbBoundsChanged,
                onShutterClick = triggerPrimaryShutter,
                onPauseResumeClick = {
                    gekkaHaptics.presetDetent()
                    viewModel.togglePauseVideoRecording()
                },
                onVideoSnapshotClick = {
                    if (viewModel.markTakingVideoSnapshot()) {
                        gekkaHaptics.shutterPress()
                        val surface = viewfinderHolder[0]
                        if (surface != null) {
                            surface.captureGradedVideoSnapshot { bmp ->
                                viewModel.onVideoSnapshotCaptured(bmp)
                            }
                        } else {
                            viewModel.onVideoSnapshotCaptured(null)
                        }
                    }
                },
                onFlipClick = {
                    val flipped = viewModel.flipCamera()
                    if (flipped) {
                        focusIndicatorOffset = null
                        viewfinderHolder[0]?.triggerCameraFlipAnimation()
                    }
                    flipped
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Editorial Borderless Mode Switcher quietly anchored BELOW the Shutter
            BottomModeRow(
                activeMode = state.captureMode,
                enabled = !state.isRecordingVideo && !state.isCapturing,
                onSelectMode = viewModel::setCaptureMode
            )
        }

        // In-tree SettingsSheet: zero separate Dialog window (zero 3:4/1:1 inset twitch & zero back squish)
        SettingsSheet(
            visible = state.isSettingsSheetOpen,
            viewModel = settingsViewModel,
            onDismiss = viewModel::closeSettingsSheet
        )

        SimpleTweakSheet(
            visible = state.isTweakSheetOpen,
            presetName = state.activePreset.name,
            tweak = state.tweak,
            hasExtraPresetOverrides = state.opticalFx.grain != state.activePreset.defaultOpticalFx.grain ||
                state.opticalFx.glowEnabled != state.activePreset.defaultOpticalFx.glowEnabled,
            onUpdateTweak = viewModel::updateTweak,
            onReset = viewModel::resetFineTweak,
            onSaveNewPresetClick = viewModel::openSavePresetDialog,
            onDismiss = viewModel::closeTweakSheet
        )

        // Full-screen warm softbox screen flash for front-camera selfies
        SelfieScreenFlashOverlay(
            visible = state.isSelfieScreenFlashActive,
            modifier = Modifier.fillMaxSize()
        )
    }

    if (state.isSavePresetDialogOpen) {
        SaveCustomPresetDialog(
            suggestedName = suggestLocalizedPresetName(state.activePreset.name, state.tweak),
            onConfirm = viewModel::confirmSaveCustomPreset,
            onDismiss = viewModel::closeSavePresetDialog
        )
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
