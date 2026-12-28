package com.aex.noctis.ui.editor.components

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch

private val CircleExpandEasing = CubicBezierEasing(0.12f, 0.90f, 0.18f, 1.0f)
private val CircleCollapseEasing = CubicBezierEasing(0.22f, 0.86f, 0.25f, 1.0f)

/**
 * Shared-coordinate circular morph host for `GalleryActivity`:
 * - Expands directly from the exact pixel `54.dp` circular preview thumbnail button on the Camera
 *   viewfinder into full-screen Gallery Preview (`0f -> 1f`).
 * - Collapses in the exact reverse arc (`1f -> 0f`) back into that circle for EVERY exit path:
 *   top-left `←`, System Back / edge swipe, pull-down-to-dismiss, or empty gallery.
 */
@Composable
fun GalleryCircleRevealHost(
    originBoundsPx: RectF?,
    onFinishActivity: () -> Unit,
    content: @Composable (
        chromeRevealAlpha: Float,
        isExiting: Boolean,
        onRequestExit: () -> Unit
    ) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val fallbackSizePx = with(density) { 54.dp.toPx() }
    val fallbackLeftPx = with(density) { 24.dp.toPx() }
    val fallbackBottomPadPx = with(density) { 120.dp.toPx() }

    val progress = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 330, easing = CircleExpandEasing)
        )
    }

    val requestExit: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 270, easing = CircleCollapseEasing)
                )
                onFinishActivity()
            }
        }
    }

    // Root BackHandler (lowest priority — inner EditMode & !showChrome BackHandlers run first)
    BackHandler(enabled = true) {
        requestExit()
    }

    val p = progress.value.coerceIn(0f, 1f)
    val chromeRevealAlpha = ((p - 0.36f) / 0.64f).coerceIn(0f, 1f)
    val morphShape = remember(originBoundsPx, p, fallbackSizePx, fallbackLeftPx, fallbackBottomPadPx) {
        GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val origin = originBoundsPx ?: RectF(
                fallbackLeftPx,
                (h - fallbackBottomPadPx - fallbackSizePx).coerceAtLeast(0f),
                fallbackLeftPx + fallbackSizePx,
                (h - fallbackBottomPadPx).coerceAtLeast(fallbackSizePx)
            )
            val left = lerp(origin.left, 0f, p)
            val top = lerp(origin.top, 0f, p)
            val right = lerp(origin.right, w, p)
            val bottom = lerp(origin.bottom, h, p)
            val startRadius = minOf(origin.width(), origin.height()) / 2f
            val radius = lerp(startRadius, 0f, p).coerceAtLeast(0f)
            addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                    cornerRadius = CornerRadius(radius, radius)
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .graphicsLayer {
                clip = p < 0.999f
                shape = morphShape
                // Keep outer window subtly fading only at the very final 8% of collapse for zero snap
                alpha = if (p < 0.08f) (p / 0.08f).coerceIn(0f, 1f) else 1f
            }
    ) {
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        val innerModifier = if (w > 0f && h > 0f && p < 0.999f) {
            val origin = originBoundsPx ?: RectF(
                fallbackLeftPx,
                (h - fallbackBottomPadPx - fallbackSizePx).coerceAtLeast(0f),
                fallbackLeftPx + fallbackSizePx,
                (h - fallbackBottomPadPx).coerceAtLeast(fallbackSizePx)
            )
            val startScale = maxOf(origin.width() / w, origin.height() / (w * 0.78f)).coerceIn(0.14f, 0.28f)
            val currentScale = lerp(startScale, 1f, p)
            val dx = origin.centerX() - (w / 2f)
            val dy = origin.centerY() - (h / 2f)
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = currentScale
                    scaleY = currentScale
                    translationX = lerp(dx, 0f, p)
                    translationY = lerp(dy, 0f, p)
                }
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = innerModifier) {
            content(chromeRevealAlpha, isExiting, requestExit)
        }
    }
}
