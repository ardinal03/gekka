package com.aex.noctis.ui.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.engine.shader.NoctisViewfinderSurface
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Dark Pro-Minimalist Leica/Halide instant viewfinder screen for Noctis.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    createViewfinderSurface: (Context) -> NoctisViewfinderSurface
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(state.feedback) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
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
        // 1. Live OpenGL ES 3.2 Viewfinder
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
                factory = { ctx -> createViewfinderSurface(ctx) },
                update = { surface ->
                    surface.updateGrade(state.resolvedGrade)
                    surface.updateLut(state.activeLutData)
                }
            )

            // Tap-to-focus Warm Amber reticle
            focusIndicatorOffset?.let { pt ->
                Box(
                    modifier = Modifier
                        .offset { IntOffset((pt.x - 36f).roundToInt(), (pt.y - 36f).roundToInt()) }
                        .size(72.dp)
                        .border(1.5.dp, NoctisColors.AccentAmber, CircleShape)
                )
            }

            // Timer countdown center overlay
            if (state.countdownSeconds > 0) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.countdownSeconds.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = NoctisColors.AccentAmber
                    )
                }
            }
        }

        // 2. Top Minimal Leica Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = NoctisDimens.SpaceMd, vertical = NoctisDimens.SpaceSm)
        ) {
            TopMinimalBar(
                activePresetName = state.activePreset.name,
                flashMode = state.flashMode,
                timerOption = state.timerOption,
                onFlashClick = viewModel::cycleFlashMode,
                onTimerClick = viewModel::cycleTimer,
                onPresetBadgeClick = viewModel::openTweakSheet,
                onSettingsClick = viewModel::onSettingsClicked
            )

            AnimatedVisibility(visible = state.showStandardModeBanner, enter = fadeIn(), exit = fadeOut()) {
                StandardModeBanner(
                    text = NoctisStringMapper.deviceTierBadge(state.deviceIdentity),
                    onDismiss = viewModel::dismissStandardModeBanner
                )
            }

            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb ->
                    FeedbackBanner(text = resolveFeedbackText(fb))
                }
            }
        }

        // 3. Bottom One-Handed Leica Control Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, NoctisColors.BackgroundPure.copy(alpha = 0.88f), NoctisColors.BackgroundPure)
                    )
                )
                .navigationBarsPadding()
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

            if (state.activeLens != LensType.FRONT && state.availableBackLenses.isNotEmpty()) {
                AdaptiveLensPills(
                    lenses = state.availableBackLenses,
                    activeLens = state.activeLens,
                    onSelectLens = viewModel::selectLens
                )
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))

            // Active preset Indonesian tagline + quick tweak trigger
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NoctisDimens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = NoctisStringMapper.presetTagline(state.activePreset),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(NoctisDimens.SpaceSm))
                Surface(
                    shape = RoundedCornerShape(NoctisDimens.PillCorner),
                    color = NoctisColors.SurfacePill,
                    border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
                    modifier = Modifier.clickable(onClick = viewModel::openTweakSheet)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.action_tweak),
                            tint = NoctisColors.AccentAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_tweak),
                            style = MaterialTheme.typography.labelMedium,
                            color = NoctisColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))

            PresetCarousel(
                presets = state.presets,
                activePresetId = state.activePreset.id,
                onSelectPreset = { viewModel.selectPreset(it) },
                onToggleFavorite = viewModel::toggleFavorite
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            ModeToggleRow(
                activeMode = state.captureMode,
                onSelectMode = viewModel::setCaptureMode
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            BottomThumbBar(
                captureMode = state.captureMode,
                isCapturing = state.isCapturing,
                hasFrontCamera = state.hasFrontCamera,
                onGalleryClick = viewModel::onGalleryClicked,
                onShutterClick = viewModel::onShutterClicked,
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
}

@Composable
private fun TopMinimalBar(
    activePresetName: String,
    flashMode: FlashMode,
    timerOption: TimerOption,
    onFlashClick: () -> Unit,
    onTimerClick: () -> Unit,
    onPresetBadgeClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onFlashClick) {
                Icon(
                    imageVector = when (flashMode) {
                        FlashMode.OFF -> Icons.Outlined.FlashOff
                        FlashMode.AUTO -> Icons.Outlined.FlashAuto
                        FlashMode.ON -> Icons.Outlined.FlashOn
                    },
                    contentDescription = stringResource(R.string.cd_flash),
                    tint = if (flashMode == FlashMode.OFF) NoctisColors.TextPrimary else NoctisColors.AccentAmber
                )
            }
            Surface(
                shape = RoundedCornerShape(NoctisDimens.PillCorner),
                color = NoctisColors.SurfacePill,
                modifier = Modifier.clickable(onClick = onTimerClick)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = stringResource(R.string.cd_timer),
                        tint = if (timerOption == TimerOption.OFF) NoctisColors.TextSecondary else NoctisColors.AccentAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when (timerOption) {
                            TimerOption.OFF -> stringResource(R.string.timer_off)
                            TimerOption.THREE_SEC -> stringResource(R.string.timer_3s)
                            TimerOption.TEN_SEC -> stringResource(R.string.timer_10s)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.TextPrimary
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(NoctisDimens.PillCorner),
            color = NoctisColors.SurfacePill,
            border = BorderStroke(1.dp, NoctisColors.AccentAmber.copy(alpha = 0.45f)),
            modifier = Modifier.clickable(onClick = onPresetBadgeClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(NoctisColors.AccentAmber)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = activePresetName,
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.TextPrimary
                )
            }
        }

        IconButton(onClick = onSettingsClick) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                tint = NoctisColors.TextPrimary
            )
        }
    }
}

@Composable
private fun AdaptiveLensPills(
    lenses: List<LensType>,
    activeLens: LensType,
    onSelectLens: (LensType) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(NoctisDimens.PillCorner),
        color = NoctisColors.SurfacePill
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lenses.forEach { lens ->
                val isSelected = lens == activeLens
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) NoctisColors.BackgroundPure else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) NoctisColors.AccentAmber else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onSelectLens(lens) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lens.pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCarousel(
    presets: List<CameraPreset>,
    activePresetId: String,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = NoctisDimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(presets, key = { it.id }) { preset ->
            val isSelected = preset.id == activePresetId
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NoctisColors.SurfaceElevated,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.DividerSubtle
                ),
                modifier = Modifier
                    .width(96.dp)
                    .clickable { onSelectPreset(preset) }
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(presetSwatchBrush(preset))
                    ) {
                        Icon(
                            imageVector = if (preset.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (preset.isFavorite) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(15.dp)
                                .clickable { onToggleFavorite(preset.id) }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartHintChip(
    hint: SmartHint,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(NoctisDimens.PillCorner),
        color = NoctisColors.SurfaceElevated,
        border = BorderStroke(1.dp, NoctisColors.AccentAmber.copy(alpha = 0.7f)),
        modifier = Modifier.padding(horizontal = NoctisDimens.SpaceMd)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(NoctisStringMapper.smartHintRes(hint.type)),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextPrimary,
                modifier = Modifier.clickable(onClick = onApply)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_apply),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber,
                modifier = Modifier
                    .clickable(onClick = onApply)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = NoctisColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeToggleRow(
    activeMode: CaptureMode,
    onSelectMode: (CaptureMode) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        CaptureMode.entries.forEach { mode ->
            val selected = mode == activeMode
            Text(
                text = stringResource(NoctisStringMapper.captureModeRes(mode)),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                modifier = Modifier.clickable { onSelectMode(mode) }
            )
        }
    }
}

@Composable
private fun BottomThumbBar(
    captureMode: CaptureMode,
    isCapturing: Boolean,
    hasFrontCamera: Boolean,
    onGalleryClick: () -> Unit,
    onShutterClick: () -> Unit,
    onFlipClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceXl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            shape = CircleShape,
            color = NoctisColors.SurfaceElevated,
            border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onGalleryClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = stringResource(R.string.cd_gallery),
                    tint = NoctisColors.TextPrimary
                )
            }
        }

        // Leica-inspired dual-ring shutter button
        val shutterCd = stringResource(R.string.cd_shutter)
        Box(
            modifier = Modifier
                .size(NoctisDimens.ShutterOuterSize)
                .clip(CircleShape)
                .border(3.dp, NoctisColors.TextPrimary, CircleShape)
                .semantics { contentDescription = shutterCd }
                .clickable(enabled = !isCapturing, onClick = onShutterClick),
            contentAlignment = Alignment.Center
        ) {
            val innerColor = when {
                captureMode == CaptureMode.VIDEO -> NoctisColors.AccentShutterRed
                isCapturing -> NoctisColors.AccentAmber
                else -> NoctisColors.TextPrimary
            }
            Box(
                modifier = Modifier
                    .size(NoctisDimens.ShutterInnerSize)
                    .clip(CircleShape)
                    .background(innerColor)
            )
        }

        Surface(
            shape = CircleShape,
            color = NoctisColors.SurfaceElevated,
            border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
            modifier = Modifier
                .size(48.dp)
                .clickable(enabled = hasFrontCamera, onClick = onFlipClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Cameraswitch,
                    contentDescription = stringResource(R.string.cd_flip_camera),
                    tint = if (hasFrontCamera) NoctisColors.TextPrimary else NoctisColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun StandardModeBanner(text: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = NoctisColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FeedbackBanner(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(NoctisDimens.PillCorner),
            color = NoctisColors.SurfaceElevated.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, NoctisColors.AccentAmber.copy(alpha = 0.6f))
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
            .padding(NoctisDimens.SpaceXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.brand_wordmark),
            style = MaterialTheme.typography.titleLarge,
            color = NoctisColors.AccentAmber
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))
        Text(
            text = stringResource(R.string.brand_attribution),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceXl))
        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.titleMedium,
            color = NoctisColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
        Text(
            text = stringResource(R.string.permission_camera_body),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = NoctisColors.AccentAmber,
                contentColor = NoctisColors.BackgroundPure
            )
        ) {
            Text(text = stringResource(R.string.permission_camera_button))
        }
    }
}

@Composable
private fun resolveFeedbackText(feedback: CameraFeedback): String = when (feedback) {
    CameraFeedback.PhotoSaved -> stringResource(R.string.feedback_photo_saved)
    CameraFeedback.CaptureFailed -> stringResource(R.string.feedback_capture_failed)
    is CameraFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
    CameraFeedback.VideoComingInM4 -> stringResource(R.string.feedback_video_m4)
    CameraFeedback.GalleryComingInM4 -> stringResource(R.string.feedback_gallery_m4)
    CameraFeedback.SettingsComingInM5 -> stringResource(R.string.feedback_settings_m5)
}

private fun presetSwatchBrush(preset: CameraPreset): Brush {
    val colors = when (preset.category) {
        PresetCategory.NATURAL -> NoctisColors.SwatchNatural
        PresetCategory.PORTRAIT -> NoctisColors.SwatchPortrait
        PresetCategory.FILM -> NoctisColors.SwatchFilm
        PresetCategory.NIGHT -> NoctisColors.SwatchNight
        PresetCategory.TRAVEL_FOOD -> NoctisColors.SwatchTravelFood
        PresetCategory.VIDEO -> NoctisColors.SwatchVideo
        PresetCategory.BW -> NoctisColors.SwatchBw
        PresetCategory.CUSTOM -> NoctisColors.SwatchCustom
    }
    return Brush.linearGradient(colors)
}
