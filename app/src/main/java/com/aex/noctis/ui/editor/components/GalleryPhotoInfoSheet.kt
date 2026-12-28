package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.ui.theme.NoctisBottomSheet
import com.aex.noctis.ui.theme.NoctisColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Flat Leica FOTOS editorial photo metadata sheet (`Detail Foto`):
 * - Displays file name, capture timestamp, resolution/MP, file size, and storage location
 *   with crisp `0.5dp` hairline dividers and zero boxy cards.
 */
@Composable
fun GalleryPhotoInfoSheet(
    visible: Boolean,
    photo: GalleryPhotoItem?,
    previewBitmap: Bitmap?,
    fileSizeBytes: Long?,
    onDismiss: () -> Unit
) {
    val dash = stringResource(R.string.placeholder_dash)
    val locale = LocalLocale.current.platformLocale
    val dateFormatted = remember(photo?.dateTakenMs, locale) {
        photo?.dateTakenMs?.takeIf { it > 0L }?.let { ms ->
            val pattern = DateFormat.getBestDateTimePattern(locale, "dd MMM yyyy HH:mm")
            SimpleDateFormat(pattern, locale).format(Date(ms))
        }
    } ?: dash
    val isVideo = photo?.isVideo == true
    val width = (photo?.width?.takeIf { it > 0 } ?: previewBitmap?.width ?: 0)
    val height = (photo?.height?.takeIf { it > 0 } ?: previewBitmap?.height ?: 0)
    val resolutionLabel = if (width > 0 && height > 0) {
        if (isVideo) {
            val longEdge = maxOf(width, height)
            when {
                longEdge >= 3800 -> stringResource(R.string.format_video_4k, width, height)
                longEdge >= 1900 -> stringResource(R.string.format_video_fhd, width, height)
                else -> stringResource(R.string.format_resolution_plain, width, height)
            }
        } else {
            val mp = (width.toLong() * height.toLong()) / 1_000_000.0
            if (mp >= 1.0) {
                stringResource(R.string.format_megapixels, width, height, mp)
            } else {
                stringResource(R.string.format_resolution_plain, width, height)
            }
        }
    } else {
        dash
    }
    val durationLabel = photo?.durationMs?.takeIf { isVideo && it > 0L }?.let(::formatVideoDuration)
    val sizeLabel = fileSizeBytes?.let { bytes ->
        val mb = bytes / (1024.0 * 1024.0)
        if (mb >= 1.0) {
            stringResource(R.string.format_megabytes, mb)
        } else {
            stringResource(R.string.format_kilobytes, bytes / 1024.0)
        }
    } ?: dash
    val locationLabel = stringResource(
        if ((photo?.id ?: -1L) >= 0L) R.string.editor_info_location_noctis else R.string.editor_info_location_device
    )
    val fileNameLabel = photo?.displayName?.takeIf { it.isNotBlank() }
        ?: if (photo != null) stringResource(R.string.fallback_photo_name) else dash

    NoctisBottomSheet(
        visible = visible,
        title = stringResource(if (isVideo) R.string.editor_info_video_title else R.string.editor_info_title),
        onDismiss = onDismiss,
        scrimAlpha = 0.56f,
        showDoneAction = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            PhotoSpecRow(
                label = stringResource(R.string.editor_info_filename),
                value = fileNameLabel
            )
            PhotoSpecHairline()
            PhotoSpecRow(
                label = stringResource(R.string.editor_info_date),
                value = dateFormatted
            )
            if (durationLabel != null) {
                PhotoSpecHairline()
                PhotoSpecRow(
                    label = stringResource(R.string.editor_info_duration),
                    value = durationLabel
                )
            }
            PhotoSpecHairline()
            PhotoSpecRow(
                label = stringResource(R.string.editor_info_resolution),
                value = resolutionLabel
            )
            PhotoSpecHairline()
            PhotoSpecRow(
                label = stringResource(R.string.editor_info_size),
                value = sizeLabel
            )
            PhotoSpecHairline()
            PhotoSpecRow(
                label = stringResource(R.string.editor_info_location),
                value = locationLabel
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PhotoSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = NoctisColors.TextSecondary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = NoctisColors.TextPrimary,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun PhotoSpecHairline() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.07f))
    )
}
