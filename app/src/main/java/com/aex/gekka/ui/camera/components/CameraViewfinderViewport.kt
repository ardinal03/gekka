package com.aex.gekka.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aex.gekka.R
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.model.ViewfinderPowerPolicy
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.engine.shader.GekkaViewfinderSurface
import com.aex.gekka.ui.camera.CaptureUiSlice
import com.aex.gekka.ui.camera.OpticsUiSlice
import com.aex.gekka.ui.camera.OverlayUiSlice
import com.aex.gekka.ui.camera.PresetUiSlice
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaHaptics
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun BoxScope.CameraViewfinderViewport(
    preset: PresetUiSlice,
    optics: OpticsUiSlice,
    capture: CaptureUiSlice,
    overlay: OverlayUiSlice,
    powerPolicy: ViewfinderPowerPolicy,
    deviceRotationDegrees: Int,
    isHostResumed: Boolean,
    isPhotoMode: Boolean,
    isRecordingVideo: Boolean,
    isFramedMatte: Boolean,
    isIdlePanel: Boolean,
    isFilterStudioPanel: Boolean,
    isFlyingMenuPanel: Boolean,
    isAnyOverlayOpen: Boolean,
    rootOrigin: Offset,
    animatedAspect: Float,
    animatedVfTopPad: Dp,
    animatedVfBottomPad: Dp,
    statusTopDp: Dp,
    safeBottomFramedPad: Dp,
    focusIndicatorOffset: Offset?,
    focusTapSeq: Long,
    isDraggingEv: Boolean,
    evDragContinuousValue: Float?,
    isPinchingZoom: Boolean,
    currentEvOffset: Int,
    currentBaselineEv: Int,
    currentEvRange: IntRange,
    shutterCurtainAlpha: Animatable<Float, AnimationVector1D>,
    viewfinderHolder: Array<GekkaViewfinderSurface?>,
    createViewfinderSurface: (android.content.Context) -> GekkaViewfinderSurface,
    haptic: HapticFeedback,
    gekkaHaptics: GekkaHaptics,
    onFlipSettled: () -> Unit,
    onDismissAllOverlays: () -> Unit,
    onFocusUpdated: (Offset?) -> Unit,
    onFocusTapSeqIncrement: () -> Unit,
    onFocusActivityIncrement: () -> Unit,
    onDraggingEvChanged: (Boolean) -> Unit,
    onEvDragContinuousChanged: (Float?) -> Unit,
    onPinchingZoomChanged: (Boolean) -> Unit,
    onTapToFocus: (Float, Float, Int, Int) -> Unit,
    onLongPressLockAeAf: (Float, Float, Int, Int) -> Boolean,
    onSetAeLockSuspendedForEvDrag: (Boolean) -> Unit,
    onSetExposureOffsetSteps: (Int) -> Unit,
    onPinchZoomBy: (Float) -> Unit,
    onCyclePresetBySwipe: (Int) -> Unit,
    onFlipCamera: () -> Boolean,
    onSelectLens: (LensType) -> Unit,
    onZoomRatioChange: (Float) -> Unit,
    onApplySmartHint: () -> Unit,
    onDismissSmartHint: () -> Unit,
    onDismissSwipeWhisper: () -> Unit
) {
    val latestFocusOffset by rememberUpdatedState(focusIndicatorOffset)
    val latestIsAnyOverlayOpen by rememberUpdatedState(isAnyOverlayOpen)
    val latestCurrentEvOffset by rememberUpdatedState(currentEvOffset)
    val latestCurrentBaselineEv by rememberUpdatedState(currentBaselineEv)
    val latestCurrentEvRange by rememberUpdatedState(currentEvRange)
    val latestEvDragContinuous by rememberUpdatedState(evDragContinuousValue)
    val latestOnFlipSettled by rememberUpdatedState(onFlipSettled)
    val latestOnDismissAllOverlays by rememberUpdatedState(onDismissAllOverlays)
    val latestOnTapToFocus by rememberUpdatedState(onTapToFocus)
    val latestOnLongPressLockAeAf by rememberUpdatedState(onLongPressLockAeAf)
    val latestOnPinchZoomBy by rememberUpdatedState(onPinchZoomBy)
    val latestOnSetExposureOffsetSteps by rememberUpdatedState(onSetExposureOffsetSteps)
    val latestOnCyclePresetBySwipe by rememberUpdatedState(onCyclePresetBySwipe)
    val latestOnFlipCamera by rememberUpdatedState(onFlipCamera)

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            createViewfinderSurface(ctx).also { surface ->
                surface.setOnFlipSettledListener { latestOnFlipSettled() }
                viewfinderHolder[0] = surface
                if (isHostResumed) {
                    surface.onHostResume()
                }
            }
        },
        update = { surface ->
            surface.setOnFlipSettledListener { latestOnFlipSettled() }
            surface.updateGradeAndLut(preset.resolvedGrade, preset.activeLutData)
            surface.updatePowerPolicy(powerPolicy)
            surface.updateMirrorFrontCamera(overlay.mirrorFrontCamera)
        },
        onRelease = { surface ->
            surface.setOnFlipSettledListener(null)
            surface.onHostStop()
            viewfinderHolder[0] = null
        }
    )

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
                            isFocusReticleActive = { latestFocusOffset != null },
                            isOverlayOpen = { latestIsAnyOverlayOpen },
                            onSwipeDownDismissOverlay = { latestOnDismissAllOverlays() },
                            onTapFocus = { offset, boxSize ->
                                if (latestIsAnyOverlayOpen) {
                                    latestOnDismissAllOverlays()
                                    return@detectViewfinderGestures
                                }
                                onFocusUpdated(offset)
                                onFocusTapSeqIncrement()
                                onFocusActivityIncrement()
                                onEvDragContinuousChanged(null)
                                val nx = (offset.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (offset.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                latestOnTapToFocus(nx, ny, boxSize.width, boxSize.height)
                            },
                            onLongPressLock = { offset, boxSize ->
                                if (latestIsAnyOverlayOpen) return@detectViewfinderGestures
                                val nx = (offset.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (offset.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                if (latestOnLongPressLockAeAf(nx, ny, boxSize.width, boxSize.height)) {
                                    gekkaHaptics.horizonSnap()
                                    onFocusUpdated(offset)
                                    onFocusTapSeqIncrement()
                                    onFocusActivityIncrement()
                                    onEvDragContinuousChanged(null)
                                }
                            },
                            onPinchStart = { onPinchingZoomChanged(true) },
                            onPinchZoom = { factor -> latestOnPinchZoomBy(factor) },
                            onPinchEnd = { onPinchingZoomChanged(false) },
                            onEvDragStart = {
                                onDraggingEvChanged(true)
                                onEvDragContinuousChanged(latestCurrentEvOffset.toFloat())
                                onFocusActivityIncrement()
                                onSetAeLockSuspendedForEvDrag(true)
                            },
                            onEvDragDeltaPx = { dy ->
                                val evRange = latestCurrentEvRange
                                val curEv = latestCurrentEvOffset
                                val span = (evRange.last - evRange.first).coerceAtLeast(1).toFloat()
                                val fullDragPx = 210.dp.toPx()
                                val base = latestEvDragContinuous ?: curEv.toFloat()
                                val nextContinuous = (base - (dy / fullDragPx) * span)
                                    .coerceIn(evRange.first.toFloat(), evRange.last.toFloat())
                                onEvDragContinuousChanged(nextContinuous)
                                val nextStep = nextContinuous.roundToInt().coerceIn(evRange)
                                if (nextStep != curEv) {
                                    if (nextStep == latestCurrentBaselineEv) {
                                        gekkaHaptics.horizonSnap()
                                    } else {
                                        gekkaHaptics.dialTick()
                                    }
                                    latestOnSetExposureOffsetSteps(nextStep)
                                }
                            },
                            onEvDragEnd = {
                                onDraggingEvChanged(false)
                                onEvDragContinuousChanged(null)
                                onFocusActivityIncrement()
                                onSetAeLockSuspendedForEvDrag(false)
                            },
                            onHorizontalSwipe = { dir ->
                                gekkaHaptics.presetDetent()
                                latestOnCyclePresetBySwipe(dir)
                            },
                            onVerticalSwipeFlip = {
                                if (latestOnFlipCamera()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onFocusUpdated(null)
                                    viewfinderHolder[0]?.triggerCameraFlipAnimation()
                                }
                            }
                        )
                    }
            )

            if (shutterCurtainAlpha.value > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = shutterCurtainAlpha.value))
                )
            }

            val evSpan = (optics.evRange.last - optics.evRange.first).coerceAtLeast(1).toFloat()
            val continuousEvFraction = evDragContinuousValue?.let { v ->
                ((v - optics.evRange.first) / evSpan).coerceIn(0f, 1f)
            }
            val bottomHudInsetDp = if (isFramedMatte) 0.dp else safeBottomFramedPad
            ViewfinderHudOverlays(
                gridEnabled = overlay.gridEnabled,
                isHostResumed = isHostResumed,
                focusIndicatorOffset = focusIndicatorOffset,
                focusTapSeq = focusTapSeq,
                isAeAfLocked = optics.isAeAfLocked,
                isDraggingEv = isDraggingEv,
                continuousEvFraction = continuousEvFraction,
                exposureOffset = optics.exposureOffset,
                baselineExposureOffset = optics.baselineExposureOffset,
                evRange = optics.evRange,
                isPinchingZoom = isPinchingZoom,
                currentZoomRatio = optics.currentZoomRatio,
                presetSwipeBannerName = preset.presetSwipeBannerName,
                presetSwipeTagline = com.aex.gekka.ui.resources.GekkaStringMapper.presetTagline(preset.activePreset),
                topBannerInsetDp = if (isFramedMatte) 24.dp else statusTopDp + 64.dp,
                bottomHudInsetDp = bottomHudInsetDp,
                countdownSeconds = capture.countdownSeconds
            )

            if (isPhotoMode &&
                preset.opticalFx.dateStampEnabled &&
                !isFlyingMenuPanel
            ) {
                val liveDateText = remember(preset.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format()
                }
                DateStampOverlayPreview(
                    dateStampText = liveDateText,
                    deviceRotationDegrees = deviceRotationDegrees,
                    bottomInsetDp = bottomHudInsetDp
                )
            }

            val showSmartHint = overlay.activeHint != null &&
                overlay.feedback == null &&
                !overlay.showStandardModeBanner &&
                preset.presetSwipeBannerName == null &&
                !overlay.isTweakSheetOpen &&
                !overlay.isSettingsSheetOpen &&
                (isIdlePanel ||
                    (isFilterStudioPanel && overlay.activeHint.action == SmartHintAction.EnableFlash))
            AnimatedVisibility(
                visible = showSmartHint,
                enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.80f, stiffness = 480f)) { -it / 3 },
                exit = fadeOut(tween(130)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFramedMatte) 12.dp else statusTopDp + 56.dp)
            ) {
                overlay.activeHint?.let { hint ->
                    SmartHintChip(
                        hint = hint,
                        onApply = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onApplySmartHint()
                        },
                        onDismiss = onDismissSmartHint
                    )
                }
            }

            val showSwipeWhisper = overlay.showSwipeWhisper &&
                !showSmartHint &&
                preset.presetSwipeBannerName == null &&
                !isRecordingVideo &&
                isIdlePanel &&
                !overlay.isTweakSheetOpen &&
                !overlay.isSettingsSheetOpen
            LaunchedEffect(showSwipeWhisper) {
                if (showSwipeWhisper) {
                    delay(5_500L.milliseconds)
                    onDismissSwipeWhisper()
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

    AnimatedVisibility(
        visible = optics.activeLens != LensType.FRONT &&
            optics.availableBackLenses.isNotEmpty() &&
            isIdlePanel &&
            !overlay.isTweakSheetOpen &&
            !overlay.isSettingsSheetOpen,
        enter = fadeIn(tween(180)) + slideInHorizontally(spring(dampingRatio = 0.78f, stiffness = 460f)) { it / 2 },
        exit = fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { it / 3 },
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(top = 24.dp)
    ) {
        AdaptiveLensPills(
            lenses = optics.availableBackLenses,
            activeLens = optics.activeLens,
            currentZoomRatio = optics.currentZoomRatio,
            minZoomRatio = optics.minZoomRatio,
            maxZoomRatio = optics.maxZoomRatio,
            onSelectLens = { lens ->
                onFocusUpdated(null)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectLens(lens)
            },
            onZoomRatioChange = onZoomRatioChange
        )
    }
}
