package com.aex.gekka.ui.camera.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val SOFTBOX_WARM_CENTER = Color(0xFFFFF6EA).copy(alpha = 0.90f)
private val SOFTBOX_WARM_EDGE = Color(0xFFFFEBD2).copy(alpha = 0.96f)

/**
 * Full-screen warm softbox illumination for front-camera selfies when `Flash = ON` (or `AUTO` in
 * dark scenes). Temporarily boosts window brightness and guarantees restoration on dismiss/dispose.
 */
@Composable
fun SelfieScreenFlashOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    DisposableEffect(visible, context) {
        val window = context.findActivity()?.window
        val previousBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (visible && window != null) {
            val attrs = window.attributes
            attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            window.attributes = attrs
        }
        onDispose {
            if (visible && window != null) {
                val attrs = window.attributes
                attrs.screenBrightness = previousBrightness
                window.attributes = attrs
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(75)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(SOFTBOX_WARM_CENTER, SOFTBOX_WARM_EDGE)
                    )
                )
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
