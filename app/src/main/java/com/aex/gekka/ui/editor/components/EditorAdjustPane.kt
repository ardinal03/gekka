package com.aex.gekka.ui.editor.components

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class AdjustParam {
    BRIGHTNESS,
    WARMTH,
    CLARITY
}

/**
 * Tab 2 (`Atur`) of the Photo Editor — Dark Leica Hardware Strip matching `HiddenProBar` & `QuickControlTray`:
 * - Compact 3-column hardware selector (`Terang` · `Hangat` · `Tajam`) with tabular values,
 *   Amber LED bar under the active parameter, and active override dots.
 * - Single shared bipolar `GekkaExpressiveSlider` (`-1..1`) directly below with fixed-width
 *   signed `%` readout (left) and fixed `36dp` fading Reset slot (right, 0px shift).
 */
@Composable
internal fun EditorAdjustPane(
    tweak: SimpleTweak,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var activeParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }

    val activeValue = when (activeParam) {
        AdjustParam.BRIGHTNESS -> tweak.brightness
        AdjustParam.WARMTH -> tweak.warmth
        AdjustParam.CLARITY -> tweak.clarity
    }
    val isActiveModified = abs(activeValue) > 0.005f

    val resetAlpha by animateFloatAsState(
        targetValue = if (isActiveModified) 1f else 0f,
        animationSpec = tween(160),
        label = "editor_adj_reset_alpha"
    )
    val resetScale by animateFloatAsState(
        targetValue = if (isActiveModified) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "editor_adj_reset_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd, vertical = 4.dp)
    ) {
        // Row 1: Symmetrical 3-column Dark Leica hardware selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdjustHardwareTile(
                icon = Icons.Outlined.WbSunny,
                label = stringResource(R.string.editor_adj_brightness),
                value = tweak.brightness,
                selected = activeParam == AdjustParam.BRIGHTNESS,
                onClick = { activeParam = AdjustParam.BRIGHTNESS },
                modifier = Modifier.weight(1f)
            )
            AdjustHardwareTile(
                icon = Icons.Outlined.Thermostat,
                label = stringResource(R.string.editor_adj_warmth),
                value = tweak.warmth,
                selected = activeParam == AdjustParam.WARMTH,
                onClick = { activeParam = AdjustParam.WARMTH },
                modifier = Modifier.weight(1f)
            )
            AdjustHardwareTile(
                icon = Icons.Outlined.AutoFixHigh,
                label = stringResource(R.string.editor_adj_clarity),
                value = tweak.clarity,
                selected = activeParam == AdjustParam.CLARITY,
                onClick = { activeParam = AdjustParam.CLARITY },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Row 2: Precision bipolar Expressive Slider with fixed 42dp readout & 36dp Reset slot (0px shift)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatSignedInt(activeValue),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isActiveModified) {
                    GekkaColors.AccentAmber
                } else {
                    GekkaColors.TextPrimary.copy(alpha = 0.84f)
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 44.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            GekkaExpressiveSlider(
                value = activeValue,
                onValueChange = { next ->
                    onUpdateTweak { current ->
                        when (activeParam) {
                            AdjustParam.BRIGHTNESS -> current.copy(brightness = next)
                            AdjustParam.WARMTH -> current.copy(warmth = next)
                            AdjustParam.CLARITY -> current.copy(clarity = next)
                        }
                    }
                },
                valueRange = -1f..1f,
                showValueLabel = false,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(GekkaDimens.MinTouchTarget)
                    .graphicsLayer {
                        alpha = resetAlpha
                        scaleX = resetScale
                        scaleY = resetScale
                    }
                    .then(
                        if (isActiveModified) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateTweak { current ->
                                        when (activeParam) {
                                            AdjustParam.BRIGHTNESS -> current.copy(brightness = 0f)
                                            AdjustParam.WARMTH -> current.copy(warmth = 0f)
                                            AdjustParam.CLARITY -> current.copy(clarity = 0f)
                                        }
                                    }
                                }
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = stringResource(R.string.action_reset),
                    tint = GekkaColors.TextPrimary.copy(alpha = 0.84f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AdjustHardwareTile(
    icon: ImageVector,
    label: String,
    value: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val modified = abs(value) > 0.005f

    val tileScale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "adj_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(170),
        label = "adj_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected || modified) {
            GekkaColors.AccentAmber
        } else {
            GekkaColors.TextPrimary.copy(alpha = 0.82f)
        },
        animationSpec = tween(170),
        label = "adj_tile_icon"
    )
    val valueColor by animateColorAsState(
        targetValue = if (selected || modified) {
            GekkaColors.AccentAmber
        } else {
            GekkaColors.TextPrimary.copy(alpha = 0.64f)
        },
        animationSpec = tween(170),
        label = "adj_tile_val"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (selected) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "adj_tile_led"
    )
    val textShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 1f), blurRadius = 4f)
    }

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
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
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
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                shadow = textShadow
            ),
            color = if (selected) GekkaColors.TextPrimary else GekkaColors.TextPrimary.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatSignedInt(value),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected || modified) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
                shadow = textShadow
            ),
            color = valueColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(if (selected) ledWidth else if (modified) 4.dp else 0.dp)
                .height(if (selected) 2.dp else 4.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}

private fun formatSignedInt(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return when {
        pct > 0 -> "+$pct"
        else -> "$pct"
    }
}
