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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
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
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.engine.shader.NoctisViewfinderSurface
import com.aex.noctis.ui.camera.components.AdaptiveLensPills
import com.aex.noctis.ui.camera.components.BottomThumbBar
import com.aex.noctis.ui.camera.components.CameraPermissionGate
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.camera.components.HiddenProBar
import com.aex.noctis.ui.camera.components.LookAndModeBar
import com.aex.noctis.ui.camera.components.LookDrawer
import com.aex.noctis.ui.camera.components.QuickControlTray
import com.aex.noctis.ui.camera.components.RecordingTimerPill
import com.aex.noctis.ui.camera.components.SaveCustomPresetDialog
import com.aex.noctis.ui.camera.components.SimpleTweakSheet
import com.aex.noctis.ui.camera.components.SmartHintChip
import com.aex.noctis.ui.camera.components.StandardModeBanner
import com.aex.noctis.ui.camera.components.TopMinimalBar
import com.aex.noctis.ui.camera.components.ViewfinderHudOverlays
import com.aex.noctis.ui.camera.components.ViewfinderRoundedCornerMask
import com.aex.noctis.ui.camera.components.detectViewfinderGestures
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.settings.SettingsSheet
import com.aex.noctis.ui.settings.SettingsViewModel
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Enterprise Leica LUX / Halide Framed Matte Camera Screen:
 * - Photo mode: unobstructed `3:4` rounded-corner WYSIWYG viewfinder flanked by pure AMOLED matte decks.
 * - Video mode: smoothly animates to full `9:16` WYSIWYG frame without recreating [NoctisViewfinderSurface].
 * - Collapsible Monochrome [LookDrawer] & contextual [QuickControlTray] keep idle chrome ultra-clean.
 * - Smart directional viewfinder gestures: 2-finger pinch zoom, tap-to-focus + vertical EV drag, horizontal preset swipe.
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

    LaunchedEffect(state.presetSwipeBannerName, state.presetSwipeBannerId) {
        if (state.presetSwipeBannerName != null) {
            delay(1_200L)
            viewModel.clearPresetSwipeBanner()
        }
    }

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
    var focusTriggerSeq by remember { mutableLongStateOf(0L) }
    var evDragAccumulatorPx by remember { mutableFloatStateOf(0f) }
    var isPinchingZoom by remember { mutableStateOf(false) }

    LaunchedEffect(focusIndicatorOffset, focusTriggerSeq) {
        if (focusIndicatorOffset != null) {
            delay(3_000L)
            focusIndicatorOffset = null
        }
    }

    val currentEvOffset by rememberUpdatedState(state.exposureOffset)
    val isAnyOverlayOpen by rememberUpdatedState(state.isQuickTrayOpen || state.isLookDrawerOpen)
    val isPhotoMode = state.captureMode == CaptureMode.PHOTO
    val isFramedMatte = isPhotoMode &&
        (state.photoAspectRatio == PhotoAspectRatio.RATIO_3_4 || state.photoAspectRatio == PhotoAspectRatio.RATIO_1_1)
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableFloatStateOf(0f) }
    var rootHeightPx by remember { mutableFloatStateOf(0f) }

    val fullScreenAspect = if (rootWidthPx > 0f && rootHeightPx > 0f) {
        (rootWidthPx / rootHeightPx).coerceIn(0.35f, 1.5f)
    } else {
        9f / 19.5f
    }
    val resolvedTargetAspect = when {
        !isPhotoMode -> fullScreenAspect
        state.photoAspectRatio == PhotoAspectRatio.RATIO_3_4 -> 3f / 4f
        state.photoAspectRatio == PhotoAspectRatio.RATIO_1_1 -> 1f
        state.photoAspectRatio == PhotoAspectRatio.RATIO_9_16 -> 9f / 16f
        else -> fullScreenAspect
    }
    val animatedAspect by animateFloatAsState(
        targetValue = resolvedTargetAspect,
        animationSpec = tween(220),
        label = "vf_aspect"
    )

    val viewfinderCorner by animateDpAsState(
        targetValue = when {
            isFramedMatte -> 16.dp
            isPhotoMode && state.photoAspectRatio == PhotoAspectRatio.RATIO_9_16 -> 12.dp
            else -> 0.dp
        },
        animationSpec = tween(220),
        label = "vf_corner"
    )
    val photoTopPad by animateDpAsState(
        targetValue = if (isFramedMatte) 60.dp else 0.dp,
        animationSpec = tween(220),
        label = "vf_top_pad"
    )
    val photoBottomPad by animateDpAsState(
        targetValue = when {
            !isFramedMatte -> 0.dp
            state.isLookDrawerOpen -> 252.dp
            state.proModeEnabled -> 236.dp
            else -> 166.dp
        },
        animationSpec = tween(220),
        label = "vf_bottom_pad"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
            .onGloballyPositioned { coords ->
                rootOrigin = coords.positionInRoot()
                rootWidthPx = coords.size.width.toFloat()
                rootHeightPx = coords.size.height.toFloat()
            }
    ) {
        // Fixed full-screen GLSurfaceView: NEVER resizes across mode/ratio transitions, so SurfaceFlinger
        // never stretches stale frames ("gepeng"). GPU glViewport tracks the animated framing box atomically.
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

        // Animated optical framing box synced pixel-for-pixel to GPU glViewport + rounded corner mask
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isFramedMatte) {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                    }
                )
                .padding(top = photoTopPad, bottom = photoBottomPad),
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
                                onTapFocus = { offset, boxSize ->
                                    if (isAnyOverlayOpen) {
                                        viewModel.closeQuickTray()
                                        viewModel.closeLookDrawer()
                                        return@detectViewfinderGestures
                                    }
                                    focusIndicatorOffset = offset
                                    focusTriggerSeq++
                                    evDragAccumulatorPx = 0f
                                    val nx = (offset.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (offset.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    viewModel.onTapToFocus(nx, ny)
                                },
                                onPinchStart = { isPinchingZoom = true },
                                onPinchZoom = { zoomFactor -> viewModel.onPinchZoomBy(zoomFactor) },
                                onPinchEnd = { isPinchingZoom = false },
                                onEvDragDeltaPx = { dy ->
                                    evDragAccumulatorPx -= dy
                                    val stepPx = 38.dp.toPx()
                                    val deltaSteps = (evDragAccumulatorPx / stepPx).toInt()
                                    if (deltaSteps != 0) {
                                        evDragAccumulatorPx -= deltaSteps * stepPx
                                        viewModel.setExposureOffsetSteps(currentEvOffset + deltaSteps)
                                        focusTriggerSeq++
                                    }
                                },
                                onHorizontalSwipe = { dir ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.cyclePresetBySwipe(dir)
                                }
                            )
                        }
                )

                ViewfinderRoundedCornerMask(
                    cornerRadius = viewfinderCorner,
                    modifier = Modifier.fillMaxSize()
                )

                ViewfinderHudOverlays(
                    gridEnabled = state.gridEnabled,
                    focusIndicatorOffset = focusIndicatorOffset,
                    exposureOffset = state.exposureOffset,
                    evRange = state.evRange,
                    isPinchingZoom = isPinchingZoom,
                    currentZoomRatio = state.currentZoomRatio,
                    presetSwipeBannerName = state.presetSwipeBannerName,
                    countdownSeconds = state.countdownSeconds
                )

                // Whisper Smart Hint at top edge of viewfinder (auto-hidden when tray/drawer open)
                AnimatedVisibility(
                    visible = state.activeHint != null &&
                        !state.isQuickTrayOpen &&
                        !state.isLookDrawerOpen &&
                        state.presetSwipeBannerName == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isFramedMatte) 12.dp else 96.dp)
                ) {
                    state.activeHint?.let { hint ->
                        SmartHintChip(
                            hint = hint,
                            onApply = viewModel::applySmartHint,
                            onDismiss = viewModel::dismissSmartHint
                        )
                    }
                }

                // Sleek floating Lens Pills at the bottom edge of the optical viewfinder
                // Placed as a sibling ABOVE the gesture layer & absorbs stray taps so tapping zoom NEVER triggers tap-to-focus
                if (state.activeLens != LensType.FRONT &&
                    state.availableBackLenses.isNotEmpty() &&
                    !state.isLookDrawerOpen
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                bottom = when {
                                    isFramedMatte -> 10.dp
                                    isPhotoMode && state.photoAspectRatio == PhotoAspectRatio.RATIO_9_16 -> 108.dp
                                    else -> 188.dp
                                }
                            )
                            .pointerInput(Unit) { detectTapGestures { /* Absorb stray taps inside lens pill bar */ } }
                    ) {
                        AdaptiveLensPills(
                            lenses = state.availableBackLenses,
                            activeLens = state.activeLens,
                            onSelectLens = { lens ->
                                focusIndicatorOffset = null
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectLens(lens)
                            }
                        )
                    }
                }
            }
        }

        // Top Matte Bar + Contextual Quick Control Tray
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    if (isFramedMatte) {
                        Brush.verticalGradient(listOf(NoctisColors.BackgroundPure, NoctisColors.BackgroundPure))
                    } else {
                        Brush.verticalGradient(
                            listOf(NoctisColors.BackgroundPure.copy(alpha = 0.72f), Color.Transparent)
                        )
                    }
                )
                .statusBarsPadding()
                .displayCutoutPadding()
                .pointerInput(Unit) { detectTapGestures { /* Consume stray top-bar taps */ } }
                .padding(horizontal = NoctisDimens.SpaceMd, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val hasQuickOverrides = state.timerOption != TimerOption.OFF ||
                state.gridEnabled ||
                state.proModeEnabled ||
                (isPhotoMode && (state.signatureFrame.enabled || state.photoAspectRatio != PhotoAspectRatio.RATIO_3_4))

            TopMinimalBar(
                captureMode = state.captureMode,
                photoAspectRatio = state.photoAspectRatio,
                videoQuality = state.videoQuality,
                flashMode = state.flashMode,
                isQuickTrayOpen = state.isQuickTrayOpen,
                hasActiveQuickOverrides = hasQuickOverrides,
                controlsEnabled = !state.isRecordingVideo && !state.isCapturing,
                onFlashClick = viewModel::cycleFlashMode,
                onQuickTrayToggle = viewModel::toggleQuickTray,
                onSettingsClick = viewModel::openSettingsSheet
            )

            AnimatedVisibility(
                visible = state.isQuickTrayOpen && !state.isRecordingVideo,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                QuickControlTray(
                    captureMode = state.captureMode,
                    photoAspectRatio = state.photoAspectRatio,
                    timerOption = state.timerOption,
                    gridEnabled = state.gridEnabled,
                    signatureFrame = state.signatureFrame,
                    videoQuality = state.videoQuality,
                    proModeEnabled = state.proModeEnabled,
                    onCyclePhotoAspectRatio = viewModel::cyclePhotoAspectRatio,
                    onCycleTimer = viewModel::cycleTimer,
                    onToggleGrid = viewModel::toggleGrid,
                    onCycleSignatureFrame = viewModel::cycleSignatureFrameQuick,
                    onCycleVideoQuality = viewModel::cycleVideoQualityQuick,
                    onToggleProMode = viewModel::toggleProModeQuick
                )
            }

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

        // Bottom Matte Deck: ultra-clean idle Look+Mode bar OR inline expanding LookDrawer + Shutter
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    if (isFramedMatte) {
                        Brush.verticalGradient(listOf(NoctisColors.BackgroundPure, NoctisColors.BackgroundPure))
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                NoctisColors.BackgroundPure.copy(alpha = 0.86f),
                                NoctisColors.BackgroundPure
                            )
                        )
                    }
                )
                .pointerInput(Unit) { detectTapGestures { /* Consume stray chrome taps */ } }
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(top = 6.dp, bottom = NoctisDimens.SpaceMd),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = state.proModeEnabled && !state.isLookDrawerOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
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

            AnimatedVisibility(
                visible = state.isLookDrawerOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    LookDrawer(
                        presets = state.presets,
                        activePreset = state.activePreset,
                        tagline = NoctisStringMapper.presetTagline(state.activePreset),
                        intensity = state.tweak.intensity,
                        onSelectPreset = { preset ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.selectPreset(preset)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onIntensityChange = { v -> viewModel.updateTweak { it.copy(intensity = v) } },
                        onOpenFineTweak = viewModel::openTweakSheet,
                        onClose = viewModel::closeLookDrawer
                    )
                    Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
                }
            }

            AnimatedVisibility(
                visible = !state.isLookDrawerOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column {
                    LookAndModeBar(
                        activePresetName = state.activePreset.name,
                        isLookDrawerOpen = state.isLookDrawerOpen,
                        captureMode = state.captureMode,
                        modeSwitchEnabled = !state.isRecordingVideo && !state.isCapturing,
                        onToggleLookDrawer = viewModel::toggleLookDrawer,
                        onSelectMode = viewModel::setCaptureMode
                    )
                    Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
                }
            }

            BottomThumbBar(
                captureMode = state.captureMode,
                isCapturing = (state.isCapturing && state.countdownSeconds == 0) || state.isTransitioningVideo,
                isRecordingVideo = state.isRecordingVideo,
                hasFrontCamera = state.hasFrontCamera,
                lastPhotoThumbnail = state.lastPhotoThumbnail,
                onGalleryClick = {
                    if (!state.isRecordingVideo && !state.isCapturing) {
                        val latestUri = state.lastSavedUri
                        if (latestUri != null) {
                            onOpenGalleryEditor(latestUri)
                        } else {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    }
                },
                onGalleryLongClick = {
                    if (!state.isRecordingVideo && !state.isCapturing) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
