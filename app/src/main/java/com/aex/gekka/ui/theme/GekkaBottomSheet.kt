package com.aex.gekka.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import kotlinx.coroutines.launch

/**
 * In-hierarchy Gekka Editorial Bottom Sheet:
 * - Lives directly inside the screen's Compose tree (zero separate Dialog window -> zero
 *   WindowInsets/SurfaceView 3:4/1:1 twitch on dismiss & zero predictive-back scale squish).
 * - Dismisses via outside tap (when [dismissOnScrimTap] is true), `Selesai`, system Back,
 *   or a deliberate downward drag (>110dp) on the top handle/header zone.
 * - Supports [scrimAlpha] = `0f` for live-grading sheets like `SimpleTweakSheet` so the
 *   viewfinder/photo remains 100% bright and true-color while tweaking sliders.
 */
@Composable
fun GekkaBottomSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    scrimAlpha: Float = 0.68f,
    dismissOnScrimTap: Boolean = true,
    showDoneAction: Boolean = true,
    headerAction: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var liveDragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestVisible by rememberUpdatedState(visible)

    LaunchedEffect(visible) {
        if (visible) {
            isDragging = false
            liveDragOffsetY = 0f
            dragOffsetY.snapTo(0f)
        }
    }

    BackHandler(enabled = visible, onBack = latestOnDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha.coerceIn(0f, 1f)))
                .semantics {
                    if (dismissOnScrimTap) {
                        dismiss {
                            if (latestVisible) latestOnDismiss()
                            true
                        }
                    }
                }
                .pointerInput(dismissOnScrimTap) {
                    detectTapGestures {
                        if (latestVisible && dismissOnScrimTap) {
                            latestOnDismiss()
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                        ) { it },
                        exit = slideOutVertically(
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                        ) { it }
                    )
                    .fillMaxWidth()
                    .gekkaSheetTopClearance()
                    .heightIn(max = 720.dp)
                    .graphicsLayer {
                        val activeY = if (isDragging) liveDragOffsetY else dragOffsetY.value
                        translationY = activeY.coerceAtLeast(0f)
                    }
                    .clip(RoundedCornerShape(topStart = GekkaDimens.SheetCorner, topEnd = GekkaDimens.SheetCorner))
                    .background(GekkaColors.SurfaceElevated)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .gekkaBottomBarInsets()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    if (!latestVisible) return@detectVerticalDragGestures
                                    liveDragOffsetY = dragOffsetY.value.coerceAtLeast(0f)
                                    isDragging = true
                                },
                                onDragEnd = {
                                    if (!isDragging) return@detectVerticalDragGestures
                                    val finalY = liveDragOffsetY
                                    isDragging = false
                                    scope.launch {
                                        dragOffsetY.snapTo(finalY)
                                        if (latestVisible && finalY >= dismissThresholdPx) {
                                            latestOnDismiss()
                                        } else {
                                            dragOffsetY.animateTo(
                                                0f,
                                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (!isDragging) return@detectVerticalDragGestures
                                    val finalY = liveDragOffsetY
                                    isDragging = false
                                    scope.launch {
                                        dragOffsetY.snapTo(finalY)
                                        dragOffsetY.animateTo(
                                            0f,
                                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f)
                                        )
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (!latestVisible || !isDragging) return@detectVerticalDragGestures
                                    liveDragOffsetY = (liveDragOffsetY + dragAmount).coerceAtLeast(0f)
                                }
                            )
                        }
                        .padding(top = 12.dp, start = GekkaDimens.SpaceXl, end = 14.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = GekkaColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (headerAction != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                content = headerAction
                            )
                        } else if (showDoneAction) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 64.dp, minHeight = GekkaDimens.MinTouchTarget)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(
                                            bounded = true,
                                            color = GekkaColors.AccentAmber.copy(alpha = 0.28f)
                                        ),
                                        role = Role.Button,
                                        onClick = { if (latestVisible) latestOnDismiss() }
                                    )
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = stringResource(R.string.action_done),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = GekkaColors.AccentAmber
                                )
                            }
                        }
                    }
                }

                content()
            }
        }
    }
}
