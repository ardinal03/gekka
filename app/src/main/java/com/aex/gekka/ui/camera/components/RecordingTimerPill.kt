package com.aex.gekka.ui.camera.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import java.util.Locale

@Composable
fun RecordingTimerPill(
    elapsedSeconds: Int,
    isPaused: Boolean = false,
    isMuted: Boolean = false
) {
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    val formatted = String.format(Locale.US, "%02d:%02d", minutes, seconds)

    val pulse = rememberInfiniteTransition(label = "rec_dot_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.30f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_alpha"
    )
    val shadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.92f), offset = Offset(0f, 1.5f), blurRadius = 8f)
    }

    Row(
        modifier = Modifier
            .drawBehind {
                val rx = (size.width / 2f).coerceAtLeast(1f)
                val ry = (size.height / 2f).coerceAtLeast(1f)
                scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.36f),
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
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer { alpha = if (isPaused) 1f else dotAlpha }
                .clip(CircleShape)
                .background(if (isPaused) GekkaColors.AccentAmber else GekkaColors.AccentShutterRed)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = GekkaHudFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                shadow = shadow
            ),
            color = if (isPaused) GekkaColors.AccentAmber else GekkaColors.TextPrimary
        )
        if (isMuted) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Outlined.MicOff,
                contentDescription = stringResource(R.string.video_mic_muted),
                tint = GekkaColors.TextSecondary,
                modifier = Modifier.size(13.dp)
            )
        }
        if (isPaused) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.video_state_paused).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    shadow = shadow
                ),
                color = GekkaColors.AccentAmber
            )
        }
    }
}
