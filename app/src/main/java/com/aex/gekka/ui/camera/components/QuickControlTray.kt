package com.aex.gekka.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Portrait
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.rememberGekkaHaptics

private data class QuickTileSpec(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val active: Boolean,
    val onClick: () -> Unit
)

/**
 * Consistent 3-Column Beginner Quick Control Grid (`⊞` menu — zero jumping or duplicate tiles):
 * - Photo mode (`3×2`): `Garis & Level` · `Mode Foto` (`Standar/Malam/Potret`) · `Frame` ·
 *   `Tanggal` · `Tekstur` · `Pendar`.
 * - Video mode (`3×1`): `Garis & Level` · `Tekstur` · `Pendar`.
 * - Exposure (`Terang`) stays purely on the direct viewfinder Sun drag (zero duplicate EV ruler).
 */
@Composable
fun QuickControlTray(
    captureMode: CaptureMode,
    gridEnabled: Boolean,
    signatureFrame: SignatureFrameConfig,
    sceneBoost: PhotoSceneBoost,
    availableSceneBoosts: List<PhotoSceneBoost>,
    opticalFx: OpticalFxState,
    recordVideoAudio: Boolean = true,
    hasAudioPermission: Boolean = true,
    onToggleGrid: () -> Unit,
    onToggleVideoAudio: () -> Unit = {},
    onCycleSceneBoost: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onToggleDateStamp: () -> Unit,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onClose: () -> Unit = {}
) {
    val tiles = buildList {
        add(
            QuickTileSpec(
                icon = Icons.Outlined.GridOn,
                label = stringResource(R.string.tray_grid),
                value = stringResource(if (gridEnabled) R.string.gekka_state_on else R.string.gekka_state_off),
                active = gridEnabled,
                onClick = onToggleGrid
            )
        )
        if (captureMode == CaptureMode.VIDEO) {
            val micEffectivelyOn = hasAudioPermission && recordVideoAudio
            add(
                QuickTileSpec(
                    icon = if (micEffectivelyOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                    label = stringResource(R.string.tray_video_mic),
                    value = stringResource(
                        when {
                            !hasAudioPermission -> R.string.video_mic_no_permission
                            recordVideoAudio -> R.string.video_mic_on
                            else -> R.string.video_mic_muted
                        }
                    ),
                    active = micEffectivelyOn,
                    onClick = onToggleVideoAudio
                )
            )
        }
        if (captureMode == CaptureMode.PHOTO && availableSceneBoosts.size > 1) {
            add(
                QuickTileSpec(
                    icon = when (sceneBoost) {
                        PhotoSceneBoost.STANDARD -> Icons.Outlined.PhotoCamera
                        PhotoSceneBoost.ORGANIC -> Icons.Outlined.AutoAwesome
                        PhotoSceneBoost.NIGHT -> Icons.Outlined.NightsStay
                        PhotoSceneBoost.PORTRAIT -> Icons.Outlined.Portrait
                    },
                    label = stringResource(R.string.quick_scene_boost),
                    value = stringResource(GekkaStringMapper.photoSceneBoostRes(sceneBoost)),
                    active = sceneBoost != PhotoSceneBoost.STANDARD,
                    onClick = onCycleSceneBoost
                )
            )
        }
        if (captureMode == CaptureMode.PHOTO) {
            add(
                QuickTileSpec(
                    icon = Icons.Outlined.CropFree,
                    label = stringResource(R.string.tray_frame),
                    value = when {
                        !signatureFrame.enabled -> stringResource(R.string.gekka_state_off)
                        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.frame_short_white)
                        signatureFrame.style == SignatureFrameStyle.MATTE_BLACK -> stringResource(R.string.frame_short_black)
                        signatureFrame.style == SignatureFrameStyle.POLAROID -> stringResource(R.string.frame_short_polaroid)
                        else -> stringResource(R.string.frame_short_film)
                    },
                    active = signatureFrame.enabled,
                    onClick = onCycleSignatureFrame
                )
            )
            add(
                QuickTileSpec(
                    icon = Icons.Outlined.CalendarToday,
                    label = stringResource(R.string.tray_date),
                    value = stringResource(
                        if (opticalFx.dateStampEnabled) R.string.gekka_state_on else R.string.gekka_state_off
                    ),
                    active = opticalFx.dateStampEnabled,
                    onClick = onToggleDateStamp
                )
            )
        }
        add(
            QuickTileSpec(
                icon = Icons.Outlined.Grain,
                label = stringResource(R.string.tray_grain),
                value = stringResource(GekkaStringMapper.grainLevelRes(opticalFx.grain)),
                active = opticalFx.grain != GrainLevel.OFF,
                onClick = onCycleGrain
            )
        )
        add(
            QuickTileSpec(
                icon = Icons.Outlined.AutoAwesome,
                label = stringResource(R.string.tray_glow),
                value = stringResource(
                    if (opticalFx.glowEnabled) R.string.gekka_state_on else R.string.gekka_state_off
                ),
                active = opticalFx.glowEnabled,
                onClick = onToggleGlow
            )
        )
    }

    val columns = if (captureMode == CaptureMode.VIDEO) 2 else 3
    val rows = tiles.chunked(columns)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_dismiss),
                tint = GekkaColors.TextSecondary.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }
        rows.forEachIndexed { rowIndex, rowTiles ->
            if (rowIndex > 0) {
                Spacer(modifier = Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowTiles.forEach { spec ->
                    QuickTrayTile(
                        icon = spec.icon,
                        label = spec.label,
                        value = spec.value,
                        active = spec.active,
                        onClick = spec.onClick,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowTiles.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QuickTrayTile(
    icon: ImageVector,
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberGekkaHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "quick_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(180),
        label = "quick_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.84f),
        animationSpec = tween(180),
        label = "quick_tile_tint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) {
            GekkaColors.TextPrimary
        } else {
            GekkaColors.TextPrimary.copy(alpha = 0.78f)
        },
        animationSpec = tween(180),
        label = "quick_tile_label"
    )
    val valueColor by animateColorAsState(
        targetValue = if (active) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.62f),
        animationSpec = tween(180),
        label = "quick_tile_value"
    )
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.75f),
            offset = Offset(0f, 1f),
            blurRadius = 4f
        )
    }
    val indicatorWidth by animateDpAsState(
        targetValue = if (active) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "quick_tile_led_width"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.presetDetent()
                    onClick()
                }
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                shadow = textShadow
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
                shadow = textShadow
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}
