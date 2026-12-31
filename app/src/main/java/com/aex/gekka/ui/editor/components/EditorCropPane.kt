package com.aex.gekka.ui.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.EditorCropAspect
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tab 4 (`Potong` / `Crop`): Beginner-friendly 2-row Dark Leica strip for fixing crooked horizons
 * and framing photos cleanly (`Asli · 4:3 · 3:2 · 1:1 · 16:9` + 1-tap `Putar 90°` + `Luruskan`).
 */
@Composable
fun EditorCropPane(
    cropTransform: PhotoCropTransform,
    onSelectAspect: (EditorCropAspect) -> Unit,
    onRotateClockwise: () -> Unit,
    onFlipHorizontal: () -> Unit = {},
    onStraightenChange: (Float) -> Unit,
    onStraightenDraggingChanged: (Boolean) -> Unit = {},
    onResetCrop: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val normalizedStraighten = (cropTransform.clampedStraightenDegrees / PhotoCropTransform.MAX_STRAIGHTEN_DEG)
        .coerceIn(-1f, 1f)
    val degreeInt = cropTransform.clampedStraightenDegrees.roundToInt()
    val degreeText = when {
        degreeInt > 0 -> "+$degreeInt°"
        degreeInt < 0 -> "$degreeInt°"
        else -> "0°"
    }
    val hasCropEdit = !cropTransform.isIdentity

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd, vertical = 10.dp)
    ) {
        // Row 1: Scroll-safe ratio presets + 1-tap Rotate 90° & Mirror Flip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EditorCropAspect.entries.forEach { aspect ->
                    val label = when (aspect) {
                        EditorCropAspect.ORIGINAL -> stringResource(R.string.editor_crop_free)
                        EditorCropAspect.RATIO_4_3 -> stringResource(R.string.ratio_3_4)
                        EditorCropAspect.RATIO_3_2 -> stringResource(R.string.ratio_2_3)
                        EditorCropAspect.RATIO_1_1 -> stringResource(R.string.ratio_1_1)
                        EditorCropAspect.RATIO_16_9 -> stringResource(R.string.ratio_9_16)
                    }
                    CropAspectChip(
                        label = label,
                        selected = cropTransform.aspect == aspect,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectAspect(aspect)
                        }
                    )
                }
            }

            // 1-tap Rotate 90° button
            val rotateInteraction = remember { MutableInteractionSource() }
            val rotatePressed by rotateInteraction.collectIsPressedAsState()
            val rotateScale by animateFloatAsState(
                targetValue = if (rotatePressed) 0.86f else 1f,
                animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
                label = "crop_rotate_scale"
            )
            Box(
                modifier = Modifier
                    .size(GekkaDimens.MinTouchTarget)
                    .graphicsLayer {
                        scaleX = rotateScale
                        scaleY = rotateScale
                    }
                    .clickable(
                        interactionSource = rotateInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRotateClockwise()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Rotate90DegreesCw,
                    contentDescription = stringResource(R.string.editor_crop_rotate),
                    tint = if (cropTransform.normalizedQuarterTurns != 0) {
                        GekkaColors.AccentAmber
                    } else {
                        GekkaColors.TextPrimary.copy(alpha = 0.84f)
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            // 1-tap Horizontal Mirror (`Cermin`) button
            val flipInteraction = remember { MutableInteractionSource() }
            val flipPressed by flipInteraction.collectIsPressedAsState()
            val flipScale by animateFloatAsState(
                targetValue = if (flipPressed) 0.86f else 1f,
                animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
                label = "crop_flip_scale"
            )
            Box(
                modifier = Modifier
                    .size(GekkaDimens.MinTouchTarget)
                    .graphicsLayer {
                        scaleX = flipScale
                        scaleY = flipScale
                    }
                    .clickable(
                        interactionSource = flipInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFlipHorizontal()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Flip,
                    contentDescription = stringResource(R.string.editor_crop_flip),
                    tint = if (cropTransform.flipHorizontal) {
                        GekkaColors.AccentAmber
                    } else {
                        GekkaColors.TextPrimary.copy(alpha = 0.84f)
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Row 2: Straighten bipolar slider (`-45°..+45°`) + tabular degree readout + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = degreeText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = GekkaHudFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (abs(cropTransform.clampedStraightenDegrees) > 0.4f) {
                    GekkaColors.AccentAmber
                } else {
                    GekkaColors.TextSecondary
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 44.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            val straightenDesc = stringResource(R.string.editor_crop_straighten)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = straightenDesc }
            ) {
                GekkaExpressiveSlider(
                    value = normalizedStraighten,
                    onValueChange = { norm ->
                        onStraightenChange(norm * PhotoCropTransform.MAX_STRAIGHTEN_DEG)
                    },
                    valueRange = -1f..1f,
                    showValueLabel = false,
                    onDraggingChanged = onStraightenDraggingChanged
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(GekkaDimens.MinTouchTarget)
                    .clickable(
                        enabled = hasCropEdit,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onResetCrop()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = stringResource(R.string.editor_crop_reset),
                    tint = if (hasCropEdit) {
                        GekkaColors.TextPrimary.copy(alpha = 0.84f)
                    } else {
                        GekkaColors.TextSecondary.copy(alpha = 0.28f)
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CropAspectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 560f),
        label = "crop_aspect_scale"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.78f),
        animationSpec = tween(140),
        label = "crop_aspect_color"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (selected) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "crop_aspect_led"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = GekkaDimens.MinTouchTarget, minHeight = GekkaDimens.MinTouchTarget)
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(ledWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}
