package com.aex.gekka.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.TimerOption
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

enum class TopBarMenu {
    FLASH,
    TIMER,
    FORMAT
}

private val ORDERED_TOP_VIDEO_QUALITIES = listOf(
    VideoQualityOption.FHD_1080_30,
    VideoQualityOption.FHD_1080_60,
    VideoQualityOption.UHD_4K_30,
    VideoQualityOption.UHD_4K_60
)

/**
 * Enterprise Interactive Morphing Camera Top Bar (Leica / One UI 7 / Apple Camera):
 * - Collapsed: 4 ripple-free spring-recoil actions (`Flash` · `Timer` · `Rasio`/`Kualitas` · `Setelan`)
 *   with icon scale-morph, vertical odometer roll for format label, and `60°` mechanical gear turn.
 * - Expanded: Smoothly morphs in-place into direct 1-tap option choices with Warm Amber LED bars.
 */
@Composable
fun CameraTopBar(
    captureMode: CaptureMode,
    isFrontCamera: Boolean,
    hasBackFlashUnit: Boolean = true,
    photoAspectRatio: PhotoAspectRatio,
    videoQuality: VideoQualityOption,
    flashMode: FlashMode,
    timerOption: TimerOption,
    expandedMenu: TopBarMenu?,
    controlsEnabled: Boolean,
    onExpandMenu: (TopBarMenu?) -> Unit,
    onSelectFlash: (FlashMode) -> Unit,
    onToggleVideoTorch: () -> Unit,
    onSelectTimer: (TimerOption) -> Unit,
    onSelectPhotoRatio: (PhotoAspectRatio) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onOpenSettings: () -> Unit,
    supportedVideoQualities: List<VideoQualityOption> = ORDERED_TOP_VIDEO_QUALITIES
) {
    val haptic = LocalHapticFeedback.current
    var settingsGearRotation by remember { mutableFloatStateOf(0f) }
    val animatedGearRotation by animateFloatAsState(
        targetValue = settingsGearRotation,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "topbar_gear_spin"
    )
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    AnimatedContent(
        targetState = expandedMenu,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.96f))
                .togetherWith(
                    fadeOut(tween(120)) + scaleOut(tween(120, easing = FastOutSlowInEasing), targetScale = 0.96f)
                )
        },
        label = "topbar_morph_menu"
    ) { menu ->
        when (menu) {
            null -> CollapsedTopBarRow(
                captureMode = captureMode,
                isFrontCamera = isFrontCamera,
                hasBackFlashUnit = hasBackFlashUnit,
                photoAspectRatio = photoAspectRatio,
                videoQuality = videoQuality,
                flashMode = flashMode,
                timerOption = timerOption,
                controlsEnabled = controlsEnabled,
                gearRotation = animatedGearRotation,
                textShadow = textShadow,
                onTapFlash = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (captureMode == CaptureMode.VIDEO) {
                        onToggleVideoTorch()
                    } else {
                        onExpandMenu(TopBarMenu.FLASH)
                    }
                },
                onTapTimer = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpandMenu(TopBarMenu.TIMER)
                },
                onTapFormat = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpandMenu(TopBarMenu.FORMAT)
                },
                onTapSettings = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    settingsGearRotation += 60f
                    onOpenSettings()
                }
            )

            TopBarMenu.FLASH -> InlineFlashSelectorRow(
                selected = flashMode,
                shadow = textShadow,
                onSelect = { mode ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFlash(mode)
                    onExpandMenu(null)
                }
            )

            TopBarMenu.TIMER -> InlineTimerSelectorRow(
                selected = timerOption,
                shadow = textShadow,
                onSelect = { option ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTimer(option)
                    onExpandMenu(null)
                }
            )

            TopBarMenu.FORMAT -> InlineFormatSelectorRow(
                captureMode = captureMode,
                selectedRatio = photoAspectRatio,
                selectedQuality = videoQuality,
                supportedVideoQualities = supportedVideoQualities,
                shadow = textShadow,
                onSelectRatio = { ratio ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectPhotoRatio(ratio)
                    onExpandMenu(null)
                },
                onSelectQuality = { quality ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectVideoQuality(quality)
                    onExpandMenu(null)
                }
            )
        }
    }
}

@Composable
private fun CollapsedTopBarRow(
    captureMode: CaptureMode,
    isFrontCamera: Boolean,
    hasBackFlashUnit: Boolean,
    photoAspectRatio: PhotoAspectRatio,
    videoQuality: VideoQualityOption,
    flashMode: FlashMode,
    timerOption: TimerOption,
    controlsEnabled: Boolean,
    gearRotation: Float,
    textShadow: Shadow,
    onTapFlash: () -> Unit,
    onTapTimer: () -> Unit,
    onTapFormat: () -> Unit,
    onTapSettings: () -> Unit
) {
    val formatLabel = when {
        captureMode == CaptureMode.PHOTO -> stringResource(GekkaStringMapper.photoAspectRatioRes(photoAspectRatio))
        videoQuality == VideoQualityOption.UHD_4K_30 -> stringResource(R.string.telemetry_video_4k_30)
        videoQuality == VideoQualityOption.UHD_4K_60 -> stringResource(R.string.telemetry_video_4k_60)
        videoQuality == VideoQualityOption.FHD_1080_30 -> stringResource(R.string.telemetry_video_1080_30)
        else -> stringResource(R.string.telemetry_video_1080_60)
    }

    val isVideoMode = captureMode == CaptureMode.VIDEO
    val flashSupported = if (isFrontCamera) !isVideoMode else hasBackFlashUnit
    val torchEnabled = controlsEnabled && flashSupported
    val flashIcon = when {
        !flashSupported -> Icons.Outlined.FlashOff
        isVideoMode -> if (flashMode == FlashMode.ON) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff
        flashMode == FlashMode.OFF -> Icons.Outlined.FlashOff
        flashMode == FlashMode.AUTO -> Icons.Outlined.FlashAuto
        else -> Icons.Outlined.FlashOn
    }
    val flashDesc = stringResource(
        when {
            !flashSupported -> R.string.flash_off
            isVideoMode -> if (flashMode == FlashMode.ON) R.string.flash_on else R.string.flash_off
            flashMode == FlashMode.OFF -> R.string.flash_off
            flashMode == FlashMode.AUTO -> R.string.flash_auto
            else -> R.string.flash_on
        }
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopMorphIconAction(
            icon = flashIcon,
            contentDescription = stringResource(
                if (isVideoMode) R.string.cd_torch_state else R.string.cd_flash_state,
                flashDesc
            ),
            active = flashSupported && (if (isVideoMode) flashMode == FlashMode.ON else flashMode != FlashMode.OFF),
            enabled = torchEnabled,
            onClick = onTapFlash
        )

        TopTimerAction(
            timerOption = timerOption,
            enabled = controlsEnabled,
            shadow = textShadow,
            onClick = onTapTimer
        )

        val formatCd = stringResource(
            if (captureMode == CaptureMode.PHOTO) {
                R.string.cd_photo_aspect_ratio
            } else {
                R.string.cd_video_quality_format
            },
            formatLabel
        )
        TopFormatOdometerAction(
            label = formatLabel,
            contentDescription = formatCd,
            enabled = controlsEnabled,
            shadow = textShadow,
            onClick = onTapFormat
        )

        TopMorphIconAction(
            icon = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.tray_settings),
            active = false,
            enabled = controlsEnabled,
            iconRotation = gearRotation,
            onClick = onTapSettings
        )
    }
}

@Composable
private fun TopMorphIconAction(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean,
    iconRotation: Float = 0f,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "topbar_icon_scale"
    )
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> GekkaColors.TextSecondary.copy(alpha = 0.34f)
            active -> GekkaColors.AccentAmber
            else -> GekkaColors.TextPrimary.copy(alpha = 0.90f)
        },
        animationSpec = tween(180),
        label = "topbar_icon_tint"
    )

    Box(
        modifier = Modifier
            .size(GekkaDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.80f))
                    .togetherWith(fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.80f))
            },
            label = "topbar_icon_morph"
        ) { targetIcon ->
            ShadowedTopIcon(
                icon = targetIcon,
                contentDescription = contentDescription,
                tint = tint,
                iconSize = 22.dp,
                iconRotation = iconRotation
            )
        }
    }
}

@Composable
private fun TopTimerAction(
    timerOption: TimerOption,
    enabled: Boolean,
    shadow: Shadow,
    onClick: () -> Unit
) {
    val active = timerOption != TimerOption.OFF
    val label = when (timerOption) {
        TimerOption.OFF -> stringResource(R.string.timer_off)
        TimerOption.THREE_SEC -> stringResource(R.string.timer_3s)
        TimerOption.TEN_SEC -> stringResource(R.string.timer_10s)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "topbar_timer_scale"
    )
    val tint by animateColorAsState(
        targetValue = if (active) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.90f),
        animationSpec = tween(180),
        label = "topbar_timer_tint"
    )

    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = GekkaDimens.MinTouchTarget, minHeight = GekkaDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        ShadowedTopIcon(
            icon = if (active) Icons.Outlined.Timer else Icons.Outlined.TimerOff,
            contentDescription = stringResource(R.string.cd_timer_state, label),
            tint = tint,
            iconSize = 21.dp
        )
        AnimatedVisibility(
            visible = active,
            enter = fadeIn(tween(150)) + expandHorizontally(),
            exit = fadeOut(tween(110)) + shrinkHorizontally()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        shadow = shadow
                    ),
                    color = GekkaColors.AccentAmber
                )
            }
        }
    }
}

@Composable
private fun TopFormatOdometerAction(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    shadow: Shadow,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "topbar_format_scale"
    )

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = GekkaDimens.MinTouchTarget)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                (slideInVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(160)))
                    .togetherWith(
                        slideOutVertically(tween(140, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(110))
                    )
                    .using(SizeTransform(clip = true))
            },
            label = "topbar_format_roll"
        ) { currentLabel ->
            Text(
                text = currentLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    shadow = shadow
                ),
                color = GekkaColors.TextPrimary
            )
        }
    }
}

@Composable
private fun InlineFlashSelectorRow(
    selected: FlashMode,
    shadow: Shadow,
    onSelect: (FlashMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        InlineTopOption(
            label = stringResource(R.string.flash_off),
            icon = Icons.Outlined.FlashOff,
            selected = selected == FlashMode.OFF,
            shadow = shadow,
            onClick = { onSelect(FlashMode.OFF) }
        )
        InlineTopOption(
            label = stringResource(R.string.flash_auto),
            icon = Icons.Outlined.FlashAuto,
            selected = selected == FlashMode.AUTO,
            shadow = shadow,
            onClick = { onSelect(FlashMode.AUTO) }
        )
        InlineTopOption(
            label = stringResource(R.string.flash_on),
            icon = Icons.Outlined.FlashOn,
            selected = selected == FlashMode.ON,
            shadow = shadow,
            onClick = { onSelect(FlashMode.ON) }
        )
    }
}

@Composable
private fun InlineTimerSelectorRow(
    selected: TimerOption,
    shadow: Shadow,
    onSelect: (TimerOption) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        InlineTopOption(
            label = stringResource(R.string.timer_off),
            icon = Icons.Outlined.TimerOff,
            selected = selected == TimerOption.OFF,
            shadow = shadow,
            onClick = { onSelect(TimerOption.OFF) }
        )
        InlineTopOption(
            label = stringResource(R.string.timer_3s),
            icon = Icons.Outlined.Timer,
            selected = selected == TimerOption.THREE_SEC,
            shadow = shadow,
            onClick = { onSelect(TimerOption.THREE_SEC) }
        )
        InlineTopOption(
            label = stringResource(R.string.timer_10s),
            icon = Icons.Outlined.Timer,
            selected = selected == TimerOption.TEN_SEC,
            shadow = shadow,
            onClick = { onSelect(TimerOption.TEN_SEC) }
        )
    }
}

@Composable
private fun InlineFormatSelectorRow(
    captureMode: CaptureMode,
    selectedRatio: PhotoAspectRatio,
    selectedQuality: VideoQualityOption,
    supportedVideoQualities: List<VideoQualityOption>,
    shadow: Shadow,
    onSelectRatio: (PhotoAspectRatio) -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (captureMode == CaptureMode.PHOTO) {
            PhotoAspectRatio.entries.forEach { ratio ->
                InlineTopOption(
                    label = stringResource(GekkaStringMapper.photoAspectRatioRes(ratio)),
                    subtitle = stringResource(GekkaStringMapper.photoAspectRatioSubtitleRes(ratio)),
                    icon = null,
                    selected = ratio == selectedRatio,
                    shadow = shadow,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectRatio(ratio) }
                )
            }
        } else {
            val visibleQualities = ORDERED_TOP_VIDEO_QUALITIES
                .filter { it in supportedVideoQualities }
                .ifEmpty { listOf(VideoQualityOption.FHD_1080_30) }
            visibleQualities.forEach { quality ->
                val labelRes = when (quality) {
                    VideoQualityOption.FHD_1080_30 -> R.string.video_quality_seg_1080_30
                    VideoQualityOption.FHD_1080_60 -> R.string.video_quality_seg_1080_60
                    VideoQualityOption.UHD_4K_30 -> R.string.video_quality_seg_4k_30
                    VideoQualityOption.UHD_4K_60 -> R.string.video_quality_seg_4k_60
                }
                InlineTopOption(
                    label = stringResource(labelRes),
                    icon = null,
                    selected = quality == selectedQuality,
                    shadow = shadow,
                    onClick = { onSelectQuality(quality) }
                )
            }
        }
    }
}

@Composable
private fun InlineTopOption(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    shadow: Shadow,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
        label = "topbar_opt_scale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.82f),
        animationSpec = tween(150),
        label = "topbar_opt_color"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (selected) 14.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "topbar_opt_led"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = GekkaDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                ShadowedTopIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = contentColor,
                    iconSize = 16.dp
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    shadow = shadow
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Normal,
                    shadow = shadow
                ),
                color = if (selected) GekkaColors.AccentAmber.copy(alpha = 0.85f) else GekkaColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(ledWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}

@Composable
private fun ShadowedTopIcon(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    iconSize: androidx.compose.ui.unit.Dp,
    iconRotation: Float = 0f
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.Black.copy(alpha = 0.56f),
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    translationY = 1.2.dp.toPx()
                    scaleX = 1.05f
                    scaleY = 1.05f
                    rotationZ = iconRotation
                }
        )
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { rotationZ = iconRotation }
        )
    }
}

@Composable
fun StandardModeBanner(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = GekkaDimens.SpaceXs)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = GekkaColors.TextPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(GekkaDimens.MinTouchTarget)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_dismiss),
                tint = GekkaColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun FeedbackBanner(text: String) {
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.94f),
            offset = Offset(0f, 1.5f),
            blurRadius = 9f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = GekkaDimens.SpaceXs)
            .padding(horizontal = 24.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                shadow = textShadow
            ),
            color = GekkaColors.AccentAmber,
            modifier = Modifier
                .drawBehind {
                    val rx = (size.width / 2f).coerceAtLeast(1f)
                    val ry = (size.height / 2f).coerceAtLeast(1f)
                    scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.34f),
                                    0.60f to Color.Black.copy(alpha = 0.14f),
                                    1.0f to Color.Transparent
                                ),
                                center = center,
                                radius = rx
                            ),
                            radius = rx,
                            center = center
                        )
                    }
                }
                .padding(horizontal = 12.dp, vertical = 3.dp)
        )
    }
}
