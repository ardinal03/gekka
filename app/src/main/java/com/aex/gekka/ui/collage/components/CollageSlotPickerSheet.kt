package com.aex.gekka.ui.collage.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.theme.GekkaBottomSheet
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Beginner-friendly bottom sheet for filling, replacing, swapping, or recentering a Collage slot.
 */
@Composable
internal fun CollageSlotPickerSheet(
    slotIndex: Int,
    slotCount: Int,
    hasPhotoInSlot: Boolean,
    recentPhotos: List<GalleryPhotoItem>,
    thumbnails: Map<String, Bitmap>,
    onRequestThumbnail: (MediaUri) -> Unit,
    onPickRecentPhoto: (MediaUri) -> Unit,
    onPickFromSystemGallery: () -> Unit,
    onSwapWithNextSlot: () -> Unit,
    onRecenterSlot: () -> Unit,
    onDismiss: () -> Unit
) {
    GekkaBottomSheet(
        visible = true,
        title = stringResource(R.string.collage_picker_title, slotIndex + 1),
        onDismiss = onDismiss,
        showDoneAction = false,
        headerAction = {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(GekkaColors.AccentAmber.copy(alpha = 0.14f))
                    .clickable(onClick = onPickFromSystemGallery)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = GekkaColors.AccentAmber,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.collage_pick_from_device),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = GekkaColors.AccentAmber
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            if (hasPhotoInSlot) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GekkaDimens.SpaceMd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (slotCount >= 2) {
                        SlotUtilityChip(
                            icon = Icons.Outlined.SwapHoriz,
                            label = stringResource(R.string.collage_swap_slot),
                            onClick = onSwapWithNextSlot,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SlotUtilityChip(
                        icon = Icons.Outlined.CenterFocusWeak,
                        label = stringResource(R.string.collage_recenter_slot),
                        onClick = onRecenterSlot,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (recentPhotos.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = GekkaDimens.SpaceMd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(recentPhotos, key = { it.uri.value }) { item ->
                        LaunchedEffect(item.uri.value) {
                            onRequestThumbnail(item.uri)
                        }
                        val thumb = thumbnails[item.uri.value]
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .clickable { onPickRecentPhoto(item.uri) }
                        ) {
                            if (thumb != null && !thumb.isRecycled) {
                                val img = remember(thumb) { thumb.asImageBitmap() }
                                Image(
                                    bitmap = img,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SlotUtilityChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = GekkaColors.TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = GekkaColors.TextPrimary
        )
    }
}
