package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val FILMSTRIP_ITEM_SHAPE = RoundedCornerShape(5.dp)

/**
 * Minimalist Gallery Preview Header:
 * - Left: ripple-free `←` Back button.
 * - Center: subtle tabular index (`1 / N`) when multiple Noctis photos exist.
 * - Right: ripple-free Gallery Picker icon to open any Samsung Gallery photo.
 */
@Composable
fun GalleryPreviewTopBar(
    currentIndex: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onPickOtherPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to NoctisColors.BackgroundPure.copy(alpha = 0.72f),
                0.70f to NoctisColors.BackgroundPure.copy(alpha = 0.28f),
                1.0f to Color.Transparent
            )
        )
    }
    val textShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1f), blurRadius = 6f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(topVeil)
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        PreviewIconAction(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack
        )

        if (totalCount > 1) {
            Text(
                text = "${currentIndex + 1} / $totalCount",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    shadow = textShadow
                ),
                color = NoctisColors.TextPrimary.copy(alpha = 0.78f)
            )
        } else {
            Spacer(modifier = Modifier.width(1.dp))
        }

        PreviewIconAction(
            icon = Icons.Outlined.PhotoLibrary,
            contentDescription = stringResource(R.string.cd_pick_other_photo),
            onClick = onPickOtherPhoto
        )
    }
}

/**
 * Editorial Thumb-Zone Bottom Strip (Leica Contact Sheet aesthetic):
 * - Top row: capture date/time anchored cleanly on the left (`28 Des · 16:45`), paired with a
 *   borderless Warm Amber `Edit` action on the right (zero bulky pill container).
 * - Bottom row: synced thumbnail filmstrip scrubbing across all `DCIM/Noctis` shots.
 */
@Composable
fun GalleryPreviewBottomBar(
    photos: List<GalleryPhotoItem>,
    currentIndex: Int,
    thumbnailBitmaps: Map<String, Bitmap>,
    canEdit: Boolean,
    onRequestThumbnail: (MediaUri) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onEnterEditMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val activePhoto = photos.getOrNull(currentIndex)
    val dateLabel = remember(activePhoto?.dateTakenMs) {
        activePhoto?.dateTakenMs?.takeIf { it > 0L }?.let(::formatGalleryDate).orEmpty()
    }
    val timeLabel = remember(activePhoto?.dateTakenMs) {
        activePhoto?.dateTakenMs?.takeIf { it > 0L }?.let(::formatGalleryTime).orEmpty()
    }
    val bottomVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.28f to NoctisColors.BackgroundPure.copy(alpha = 0.62f),
                1.0f to NoctisColors.BackgroundPure.copy(alpha = 0.92f)
            )
        )
    }

    LaunchedEffect(currentIndex, photos.size) {
        if (photos.isNotEmpty() && currentIndex in photos.indices) {
            listState.animateScrollToItem(index = (currentIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bottomVeil)
            .navigationBarsPadding()
            .padding(top = 20.dp, bottom = 12.dp)
    ) {
        // Editorial metadata + borderless Edit row in thumb zone
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                if (dateLabel.isNotEmpty()) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = NoctisColors.TextPrimary
                    )
                }
                if (timeLabel.isNotEmpty()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = NoctisColors.TextSecondary.copy(alpha = 0.78f)
                    )
                }
            }

            val editInteraction = remember { MutableInteractionSource() }
            val editPressed by editInteraction.collectIsPressedAsState()
            val editScale by animateFloatAsState(
                targetValue = if (editPressed) 0.90f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                label = "preview_edit_scale"
            )

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                    .graphicsLayer {
                        scaleX = editScale
                        scaleY = editScale
                        alpha = if (canEdit) 1f else 0.38f
                    }
                    .clickable(
                        enabled = canEdit,
                        interactionSource = editInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEnterEditMode()
                        }
                    )
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = NoctisColors.AccentAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_edit),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = NoctisColors.AccentAmber
                )
            }
        }

        if (photos.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
            ) {
                itemsIndexed(
                    items = photos,
                    key = { _, item -> item.uri.value }
                ) { index, item ->
                    LaunchedEffect(item.uri.value) {
                        onRequestThumbnail(item.uri)
                    }
                    FilmstripThumbnailItem(
                        bitmap = thumbnailBitmaps[item.uri.value],
                        selected = index == currentIndex,
                        onClick = {
                            if (index != currentIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectIndex(index)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilmstripThumbnailItem(
    bitmap: Bitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val itemWidth by animateDpAsState(
        targetValue = if (selected) 44.dp else 34.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "filmstrip_w"
    )
    val itemHeight by animateDpAsState(
        targetValue = if (selected) 54.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "filmstrip_h"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber else Color.White.copy(alpha = 0.12f),
        animationSpec = tween(160),
        label = "filmstrip_border"
    )

    Box(
        modifier = Modifier
            .size(width = itemWidth, height = itemHeight)
            .clip(FILMSTRIP_ITEM_SHAPE)
            .background(Color.White.copy(alpha = 0.08f))
            .border(if (selected) 1.5.dp else 0.5.dp, borderColor, FILMSTRIP_ITEM_SHAPE)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        if (bitmap != null) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (selected) 1f else 0.68f }
            )
        }
    }
}

@Composable
private fun PreviewIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
        label = "preview_icon_scale"
    )

    Box(
        modifier = Modifier
            .size(NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = NoctisColors.TextPrimary.copy(alpha = 0.92f),
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun formatGalleryDate(epochMs: Long): String {
    val formatter = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(epochMs))
}

private fun formatGalleryTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(epochMs))
}
