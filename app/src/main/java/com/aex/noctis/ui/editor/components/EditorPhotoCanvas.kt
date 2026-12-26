package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun EditorPhotoCanvas(
    originalBitmap: Bitmap?,
    gradedBitmap: Bitmap?,
    isLoading: Boolean,
    loadFailed: Boolean,
    isComparingOriginal: Boolean,
    onCompareChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBitmap = if (isComparingOriginal) originalBitmap else (gradedBitmap ?: originalBitmap)
    val badgeShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.94f), offset = Offset(0f, 1.5f), blurRadius = 9f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(originalBitmap) {
                if (originalBitmap != null) {
                    detectTapGestures(
                        onPress = {
                            onCompareChange(true)
                            try {
                                tryAwaitRelease()
                            } finally {
                                onCompareChange(false)
                            }
                        }
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(color = NoctisColors.AccentAmber)
            }
            loadFailed || activeBitmap == null -> {
                Text(
                    text = stringResource(
                        if (loadFailed) R.string.editor_load_failed else R.string.editor_loading_photo
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary
                )
            }
            else -> {
                val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(NoctisDimens.SpaceMd)
                )

                AnimatedVisibility(
                    visible = isComparingOriginal,
                    enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f)),
                    exit = fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = NoctisDimens.SpaceLg)
                ) {
                    Text(
                        text = stringResource(R.string.editor_badge_original),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            shadow = badgeShadow
                        ),
                        color = NoctisColors.AccentAmber
                    )
                }
            }
        }
    }
}
