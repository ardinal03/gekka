package com.aex.gekka.ui.batch.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

private val BATCH_STRIP_TILE_SIZE = 42.dp
private val BATCH_STRIP_SHAPE = RoundedCornerShape(8.dp)

/**
 * Slim `42dp` horizontal filmstrip of selected batch photos:
 * - Tap any thumbnail to inspect live graded preview in the main canvas.
 * - Tap the subtle `×` badge on the active thumbnail to remove it from the batch.
 * - Tap `+` tile to add more photos (up to 20).
 */
@Composable
internal fun BatchPhotoStrip(
    photoUris: List<MediaUri>,
    selectedIndex: Int,
    thumbnails: Map<MediaUri, Bitmap>,
    onSelectPhoto: (Int) -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onOpenAddPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = GekkaDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (photoUris.size < GekkaConstants.Storage.MAX_BATCH_PHOTOS) {
                item(key = "batch_add_tile") {
                    Box(
                        modifier = Modifier
                            .size(BATCH_STRIP_TILE_SIZE)
                            .clip(BATCH_STRIP_SHAPE)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 1.dp,
                                color = GekkaColors.AccentAmber.copy(alpha = 0.45f),
                                shape = BATCH_STRIP_SHAPE
                            )
                            .clickable(role = Role.Button, onClick = onOpenAddPicker),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.batch_add_photos),
                            tint = GekkaColors.AccentAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            itemsIndexed(photoUris, key = { _, uri -> uri.value }) { index, uri ->
                val selected = index == selectedIndex
                val thumb = thumbnails[uri]
                Box(modifier = Modifier.size(BATCH_STRIP_TILE_SIZE)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(BATCH_STRIP_SHAPE)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = if (selected) 1.5.dp else 0.5.dp,
                                color = if (selected) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.10f),
                                shape = BATCH_STRIP_SHAPE
                            )
                            .clickable(role = Role.Button, onClick = { onSelectPhoto(index) }),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumb != null && !thumb.isRecycled) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GekkaColors.TextSecondary
                            )
                        }
                    }

                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.82f))
                                .clickable(role = Role.Button, onClick = { onRemovePhoto(index) }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_remove_batch_photo),
                                tint = GekkaColors.TextPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
