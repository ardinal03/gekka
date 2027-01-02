package com.aex.gekka.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.camera.CaptureUiSlice
import com.aex.gekka.ui.camera.OpticsUiSlice
import com.aex.gekka.ui.camera.OverlayUiSlice
import com.aex.gekka.ui.camera.PresetUiSlice
import com.aex.gekka.ui.camera.VideoUiSlice
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaHaptics
import com.aex.gekka.ui.theme.gekkaBottomBarInsets

internal enum class BottomDeckPanel {
    IDLE,
    FLYING_MENU,
    FILTER_STUDIO
}

@Composable
internal fun CameraBottomDeck(
    preset: PresetUiSlice,
    optics: OpticsUiSlice,
    capture: CaptureUiSlice,
    video: VideoUiSlice,
    overlay: OverlayUiSlice,
    activeBottomPanel: BottomDeckPanel,
    activeProTab: ProControlTab?,
    hasActiveQuickOverrides: Boolean,
    hasAudioPermission: Boolean,
    isAnyOverlayOpen: Boolean,
    dynamicBottomVeil: Brush,
    haptic: HapticFeedback,
    gekkaHaptics: GekkaHaptics,
    onDismissAllOverlays: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleVideoAudio: () -> Unit,
    onCycleSceneBoost: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onToggleDateStamp: () -> Unit,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onCloseQuickTray: () -> Unit,
    onSelectPresetTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onOpenTweakSheet: () -> Unit,
    onCloseLookDrawer: () -> Unit,
    onSelectProTab: (ProControlTab?) -> Unit,
    onUpdateProOverrides: ((ProOverrides) -> ProOverrides) -> Unit,
    onToggleLookDrawer: () -> Unit,
    onToggleQuickTray: () -> Unit,
    onGalleryClick: () -> Unit,
    onGalleryLongClick: () -> Unit,
    onGalleryThumbBoundsChanged: (Float, Float, Float, Float) -> Unit,
    onShutterClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onVideoSnapshotClick: () -> Unit,
    onFlipClick: () -> Boolean,
    onSelectMode: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestIsAnyOverlayOpen by androidx.compose.runtime.rememberUpdatedState(isAnyOverlayOpen)
    val latestOnDismissAllOverlays by androidx.compose.runtime.rememberUpdatedState(onDismissAllOverlays)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(dynamicBottomVeil)
            .pointerInput(Unit) {
                detectTapGestures {
                    if (latestIsAnyOverlayOpen) {
                        latestOnDismissAllOverlays()
                    }
                }
            }
            .gekkaBottomBarInsets()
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
                        captureMode = capture.captureMode,
                        gridEnabled = overlay.gridEnabled,
                        signatureFrame = capture.signatureFrame,
                        sceneBoost = capture.activeSceneBoost,
                        availableSceneBoosts = capture.availableSceneBoosts,
                        opticalFx = preset.opticalFx,
                        recordVideoAudio = video.recordVideoAudio,
                        hasAudioPermission = hasAudioPermission,
                        onToggleGrid = onToggleGrid,
                        onToggleVideoAudio = onToggleVideoAudio,
                        onCycleSceneBoost = onCycleSceneBoost,
                        onCycleSignatureFrame = onCycleSignatureFrame,
                        onToggleDateStamp = onToggleDateStamp,
                        onCycleGrain = onCycleGrain,
                        onToggleGlow = onToggleGlow,
                        onClose = onCloseQuickTray
                    )
                }

                BottomDeckPanel.FILTER_STUDIO -> {
                    LookDrawer(
                        presets = preset.presets,
                        activePresetId = preset.activePreset.id,
                        activeTab = preset.activePresetTab,
                        tweak = preset.tweak,
                        onSelectTab = { tab ->
                            gekkaHaptics.dialTick()
                            onSelectPresetTab(tab)
                        },
                        onSelectPreset = { selected ->
                            gekkaHaptics.presetDetent()
                            onSelectPreset(selected)
                        },
                        onIntensityChange = { next -> onUpdateTweak { it.copy(intensity = next) } },
                        onOpenTweakSheet = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenTweakSheet()
                        },
                        onClose = onCloseLookDrawer,
                        previewThumbnails = preset.presetThumbnails
                    )
                }

                BottomDeckPanel.IDLE -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (optics.proModeEnabled) {
                            HiddenProBar(
                                overrides = optics.proOverrides,
                                activeTab = activeProTab,
                                isoRange = optics.isoRange,
                                shutterRangeNanos = optics.shutterRangeNanos,
                                maxFocusDiopters = optics.maxFocusDiopters,
                                onSelectTab = onSelectProTab,
                                onUpdateOverrides = onUpdateProOverrides
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        BottomLookAndMenuRow(
                            activePresetName = preset.activePreset.name,
                            isLookDrawerOpen = false,
                            isQuickTrayOpen = false,
                            hasActiveQuickOverrides = hasActiveQuickOverrides,
                            quickMenuEnabled = !video.isRecordingVideo && !capture.isCapturing,
                            onToggleLookDrawer = onToggleLookDrawer,
                            onToggleQuickTray = onToggleQuickTray
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        BottomThumbBar(
            captureMode = capture.captureMode,
            isCapturing = (capture.isCapturing && capture.countdownSeconds == 0) || video.isTransitioningVideo,
            isCountdownActive = capture.countdownSeconds > 0,
            isRecordingVideo = video.isRecordingVideo,
            isVideoPaused = video.isVideoPaused,
            isFlippingCameraWhilePaused = video.isFlippingCameraWhilePaused,
            isTakingVideoSnapshot = video.isTakingVideoSnapshot,
            hasFrontCamera = optics.hasFrontCamera,
            lastSavedUri = capture.lastSavedUri,
            lastPhotoThumbnail = capture.lastPhotoThumbnail,
            pendingDevelopCount = capture.pendingDevelopCount,
            organicBurstProgress = capture.organicBurstProgress,
            onGalleryClick = onGalleryClick,
            onGalleryLongClick = onGalleryLongClick,
            onGalleryThumbBoundsChanged = onGalleryThumbBoundsChanged,
            onShutterClick = onShutterClick,
            onPauseResumeClick = onPauseResumeClick,
            onVideoSnapshotClick = onVideoSnapshotClick,
            onFlipClick = onFlipClick
        )

        Spacer(modifier = Modifier.height(6.dp))

        BottomModeRow(
            activeMode = capture.captureMode,
            enabled = !video.isRecordingVideo && !capture.isCapturing,
            onSelectMode = onSelectMode
        )
    }
}
