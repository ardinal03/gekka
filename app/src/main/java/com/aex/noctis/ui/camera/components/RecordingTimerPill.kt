package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.dp
import com.aex.noctis.ui.theme.NoctisColors
import java.util.Locale

@Composable
fun RecordingTimerPill(elapsedSeconds: Int) {
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    val formatted = String.format(Locale.US, "%02d:%02d", minutes, seconds)
    val veil = remember {
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f), Color.Transparent)
        )
    }
    val shadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 6f)
    }

    Row(
        modifier = Modifier
            .background(veil)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(NoctisColors.AccentShutterRed)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelMedium.copy(shadow = shadow),
            color = NoctisColors.TextPrimary
        )
    }
}
