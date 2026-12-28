package com.aex.noctis.ui.camera.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Thumb-Zone Smart Hint Capsule anchored cleanly above the bottom deck:
 * - Tap body to apply the suggestion, or tap `×` / swipe horizontally (>56dp) to dismiss.
 * - Soft dark glass capsule keeps zero-jargon Indonesian hints legible over any bright subject.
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

    val dragAlpha = (1f - abs(dragX.value) / flyOutPx).coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .padding(horizontal = NoctisDimens.SpaceMd)
            .graphicsLayer {
                translationX = dragX.value
                alpha = dragAlpha
            }
            .pointerInput(hint.type) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(dragX.value) >= dismissThresholdPx) {
                                val target = if (dragX.value >= 0f) flyOutPx else -flyOutPx
                                dragX.animateTo(target, animationSpec = tween(140))
                                onDismiss()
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
            .clip(CircleShape)
            .background(Color(0xCC141417))
            .border(0.75.dp, Color.White.copy(alpha = 0.10f), CircleShape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 42.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                    ),
                    role = Role.Button,
                    onClick = onApply
                )
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(NoctisColors.AccentAmber)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(NoctisStringMapper.smartHintRes(hint.type)),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_apply),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = NoctisColors.AccentAmber,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.24f)),
                    role = Role.Button,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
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
