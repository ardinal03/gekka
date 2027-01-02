package com.aex.gekka.ui.camera.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 100% Background-Free Floating Smart Hint with Swipe-to-Dismiss:
 * - Zero `×` button and zero capsule box: swipe left or right (>56dp) to smoothly dismiss,
 *   or tap directly to apply.
 */
@Composable
fun SmartHintChip(
    hint: SmartHint,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 56.dp.toPx() }
    val flyOutPx = with(density) { 180.dp.toPx() }
    val dragX = remember(hint.type) { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "hint_dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hint_dot_alpha"
    )
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(0f, 1.5f),
            blurRadius = 9f
        )
    }

    val latestOnDismiss by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    val dismissLabel = stringResource(R.string.cd_dismiss)

    Row(
        modifier = Modifier
            .graphicsLayer {
                translationX = dragX.value
                alpha = (1f - abs(dragX.value) / flyOutPx).coerceIn(0f, 1f)
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(dismissLabel) {
                        latestOnDismiss()
                        true
                    }
                )
            }
            .pointerInput(hint.type) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(dragX.value) >= dismissThresholdPx) {
                                val target = if (dragX.value >= 0f) flyOutPx else -flyOutPx
                                dragX.animateTo(target, animationSpec = tween(140))
                                latestOnDismiss()
                            } else {
                                dragX.animateTo(
                                    0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f)
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragX.animateTo(
                                0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f)
                            )
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { dragX.snapTo(dragX.value + dragAmount) }
                    }
                )
            }
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
            .drawWithCache {
                val rx = (size.width / 2f).coerceAtLeast(1f)
                val ry = (size.height / 2f).coerceAtLeast(1f)
                val c = Offset(rx, ry)
                val brush = Brush.radialGradient(
                    colorStops = HINT_SCRIM_STOPS,
                    center = c,
                    radius = rx
                )
                onDrawBehind {
                    scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
                        drawCircle(brush = brush, radius = rx, center = center)
                    }
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = true,
                    color = GekkaColors.AccentAmber.copy(alpha = 0.24f)
                ),
                role = Role.Button,
                onClick = onApply
            )
            .padding(horizontal = GekkaDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(GekkaStringMapper.smartHintRes(hint.type)),
            style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
            color = GekkaColors.TextPrimary
        )
        if (hint.action != SmartHintAction.Acknowledge) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.action_apply),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = textShadow
                ),
                color = GekkaColors.AccentAmber
            )
        }
    }
}

private val HINT_SCRIM_STOPS = arrayOf(
    0.0f to Color.Black.copy(alpha = 0.34f),
    0.60f to Color.Black.copy(alpha = 0.14f),
    1.0f to Color.Transparent
)
