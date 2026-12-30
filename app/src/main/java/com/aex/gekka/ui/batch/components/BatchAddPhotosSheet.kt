package com.aex.gekka.ui.batch.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.theme.GekkaBottomSheet
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Multi-select photo adder sheet for Batch Preset Studio:
 * - Primary button opens Android System Multi-Select Photo Picker (zero storage permissions).
 * - Inline 4-column grid lets users rapidly pick multiple recent `DCIM/Gekka` photos.
 */
@Composable
internal fun BatchAddPhotosSheet(
    visible: Boolean,
    existingUris: Set<MediaUri>,
    remainingSlots: Int,
    recentPhotos: List<GalleryPhotoItem>,
    recentThumbnails: Map<MediaUri, Bitmap>,
    onDismiss: () -> Unit,
    onPickFromDeviceGallery: () -> Unit,
    onAddSelectedPhotos: (List<MediaUri>) -> Unit
) {
    val selectedDraft = remember(visible) { mutableStateListOf<MediaUri>() }

    GekkaBottomSheet(
        visible = visible,
        title = stringResource(R.string.batch_add_sheet_title),
        onDismiss = onDismiss,
        showDoneAction = false,
        headerAction = if (selectedDraft.isNotEmpty()) {
            {
                Text(
                    text = stringResource(R.string.batch_add_selected, selectedDraft.size),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = GekkaColors.AccentAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) {
                            onAddSelectedPhotos(selectedDraft.toList())
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GekkaDimens.SpaceMd, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(
                        width = 0.75.dp,
                        color = GekkaColors.AccentAmber.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable(role = Role.Button, onClick = onPickFromDeviceGallery)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = GekkaColors.AccentAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.batch_pick_device_multi),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = GekkaColors.TextPrimary
                )
            }

            if (recentPhotos.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recentPhotos, key = { it.uri.value }) { item ->
                        val alreadyInBatch = item.uri in existingUris
                        val isPicked = item.uri in selectedDraft
                        val thumb = recentThumbnails[item.uri]
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(
                                    width = if (isPicked) 2.dp else 0.5.dp,
                                    color = if (isPicked) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = !alreadyInBatch, role = Role.Checkbox) {
                                    if (isPicked) {
                                        selectedDraft.remove(item.uri)
                                    } else if (selectedDraft.size < remainingSlots) {
                                        selectedDraft.add(item.uri)
                                    }
                                }
                        ) {
                            if (thumb != null && !thumb.isRecycled) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (alreadyInBatch || isPicked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = if (alreadyInBatch) 0.55f else 0.25f))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (alreadyInBatch) Color.White.copy(alpha = 0.35f) else GekkaColors.AccentAmber
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
