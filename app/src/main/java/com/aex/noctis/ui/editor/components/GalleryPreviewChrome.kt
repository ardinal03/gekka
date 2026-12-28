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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
private val EDIT_BUTTON_SHAPE = RoundedCornerShape(12.dp)

@Composable
fun GalleryPreviewTopBar(
    activePhoto: GalleryPhotoItem?,
    currentIndex: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onPickOtherPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(activePhoto?.dateTakenMs) {
        activePhoto?.dateTakenMs?.takeIf { it > 0L }?.let(::formatGalleryTimestamp).orEmpty()
    }
    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to NoctisColors.BackgroundPure.copy(alpha = 0.78f),
                0.72f to NoctisColors.BackgroundPure.copy(alpha = 0.34f),
                1.0f to Color.Transparent
            )
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(topVeil)
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        PreviewIconAction(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (dateLabel.isNotEmpty()) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = NoctisColors.TextPrimary
                )
            }
            if (totalCount > 0) {
                Text(
                    text = "${currentIndex + 1} / $totalCount",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = NoctisColors.TextSecondary
                )
            }
        }

        PreviewIconAction(
            icon = Icons.Outlined.PhotoLibrary,
            contentDescription = stringResource(R.string.cd_pick_other_photo),
            onClick = onPickOtherPhoto
        )
    }
}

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
    val bottomVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.30f to NoctisColors.BackgroundPure.copy(alpha = 0.56f),
                1.0f to NoctisColors.BackgroundPure.copy(alpha = 0.90f)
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
            .padding(top = 18.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (photos.size > 1) {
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
            Spacer(modifier = Modifier.height(14.dp))
        }

        val editInteraction = remember { MutableInteractionSource() }
        val editPressed by editInteraction.collectIsPressedAsState()
        val editScale by animateFloatAsState(
            targetValue = if (editPressed) 0.94f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
            label = "preview_edit_scale"
        )

        Row(
            modifier = Modifier
                .defaultMinSize(minWidth = 112.dp, minHeight = 44.dp)
                .graphicsLayer {
                    scaleX = editScale
                    scaleY = editScale
                    alpha = if (canEdit) 1f else 0.4f
                }
                .clip(EDIT_BUTTON_SHAPE)
                .background(Color.White.copy(alpha = 0.10f))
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
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = NoctisColors.AccentAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_edit),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                color = NoctisColors.TextPrimary
            )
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

private fun formatGalleryTimestamp(epochMs: Long): String {
    val formatter = SimpleDateFormat("dd MMM · HH:mm", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(epochMs))
}
