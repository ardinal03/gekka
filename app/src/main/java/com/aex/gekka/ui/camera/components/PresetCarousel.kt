package com.aex.gekka.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

private val PRESET_CARD_WIDTH = 96.dp
private val PRESET_CARD_SPACING = 8.dp
private val PRESET_CARD_SHAPE = RoundedCornerShape(12.dp)

/**
 * Compact Color-Swatch Preset Strip shared by [LookDrawer] & Gallery Re-Preset Editor:
 * - Each preset renders a curated multi-stop tone swatch reflecting its real color character
 *   plus a clean 1-line preset name (zero redundant category text).
 * - Opens centered on the active preset on frame 0 and animates smoothly on selection.
 */
@Composable
fun PresetCarousel(
    presets: List<CameraPreset>,
    activePresetId: String,
    onSelectPreset: (CameraPreset) -> Unit,
    previewThumbnails: Map<String, Bitmap> = emptyMap()
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val cardWidthPx = with(density) { PRESET_CARD_WIDTH.roundToPx() }
        val gapPx = with(density) { PRESET_CARD_SPACING.roundToPx() }
        val padPx = with(density) { GekkaDimens.SpaceMd.roundToPx() }
        val viewportWidthPx = with(density) { maxWidth.roundToPx() }
        val stridePx = (cardWidthPx + gapPx).coerceAtLeast(1)

        val activeIndex = presets.indexOfFirst { it.id == activePresetId }
        val (initialIndex, initialOffset) = if (presets.isEmpty() || activeIndex < 0) {
            0 to 0
        } else {
            val targetScrollPx = (activeIndex * stridePx - (viewportWidthPx - cardWidthPx) / 2 + padPx)
                .coerceAtLeast(0)
            (targetScrollPx / stridePx).coerceIn(0, presets.lastIndex) to (targetScrollPx % stridePx).coerceAtLeast(0)
        }

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = initialIndex,
            initialFirstVisibleItemScrollOffset = initialOffset
        )

        val listSignature = remember(presets) { presets.map { it.id } }
        LaunchedEffect(listSignature) {
            if (presets.isNotEmpty()) {
                listState.scrollToItem(initialIndex, initialOffset)
            }
        }
        LaunchedEffect(activePresetId) {
            if (activeIndex >= 0 && presets.isNotEmpty()) {
                listState.animateScrollToItem(initialIndex, initialOffset)
            }
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = GekkaDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(PRESET_CARD_SPACING)
        ) {
            items(presets, key = { it.id }) { preset ->
                PresetSwatchCard(
                    preset = preset,
                    isSelected = preset.id == activePresetId,
                    thumbnail = previewThumbnails[preset.id],
                    onClick = { onSelectPreset(preset) }
                )
            }
        }
    }
}

@Composable
private fun PresetSwatchCard(
    preset: CameraPreset,
    isSelected: Boolean,
    thumbnail: Bitmap?,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "preset_card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.09f),
        animationSpec = tween(160),
        label = "preset_border_color"
    )
    val titleColor by animateColorAsState(
        targetValue = if (isSelected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.90f),
        animationSpec = tween(160),
        label = "preset_title_color"
    )
    val swatchColors = remember(preset.id) { presetSwatchColors(preset.id) }

    Column(
        modifier = Modifier
            .width(PRESET_CARD_WIDTH)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(PRESET_CARD_SHAPE)
            .background(if (isSelected) Color(0xFF1A1712) else Color(0xFF141417))
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = borderColor,
                shape = PRESET_CARD_SHAPE
            )
            .selectable(
                selected = isSelected,
                interactionSource = interaction,
                indication = ripple(
                    bounded = true,
                    color = GekkaColors.AccentAmber.copy(alpha = 0.24f)
                ),
                role = Role.Tab,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(
                    Brush.linearGradient(
                        colors = swatchColors,
                        start = Offset.Zero,
                        end = Offset(240f, 128f)
                    )
                )
        ) {
            val validThumb = thumbnail?.takeIf { !it.isRecycled }
            androidx.compose.animation.AnimatedVisibility(
                visible = validThumb != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(100)),
                modifier = Modifier.fillMaxSize()
            ) {
                validThumb?.let { bmp ->
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val labelText = if (preset.isOriginal) {
            stringResource(R.string.preset_original_name)
        } else {
            preset.name
        }
        val situationTag = stringResource(GekkaStringMapper.presetSituationRes(preset))
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = titleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 1.dp)
        )
        Text(
            text = situationTag,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.1.sp
            ),
            color = if (isSelected) {
                GekkaColors.AccentAmber.copy(alpha = 0.80f)
            } else {
                GekkaColors.TextSecondary.copy(alpha = 0.82f)
            },
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 5.dp, end = 5.dp, bottom = 6.dp)
        )
    }
}

internal fun presetSwatchColors(presetId: String): List<Color> = when (presetId) {
    CameraPreset.ORIGINAL_ID -> listOf(Color(0xFF1F2024), Color(0xFF42444C), Color(0xFF838690))
    "gold_200" -> listOf(Color(0xFF5C3B1E), Color(0xFFC88A3B), Color(0xFFF2C97D))
    "superia_400" -> listOf(Color(0xFF223836), Color(0xFF4E7B6D), Color(0xFFC2B89A))
    "cine_800t" -> listOf(Color(0xFF0E2638), Color(0xFF245A6E), Color(0xFFD95338))
    "koda_64" -> listOf(Color(0xFF4A261B), Color(0xFFA84A28), Color(0xFFD9A75A))
    "velvia_50" -> listOf(Color(0xFF184A5E), Color(0xFF388A65), Color(0xFFE69938))
    "hp5_400_bw" -> listOf(Color(0xFF262628), Color(0xFF78787D), Color(0xFFC8C8CE))
    "trix_400_bw" -> listOf(Color(0xFF0B0B0D), Color(0xFF4B4B50), Color(0xFFEAEAEF))
    "cyber_2004" -> listOf(Color(0xFF283E58), Color(0xFF6892B8), Color(0xFFE0D5C2))
    "finepix_chrome" -> listOf(Color(0xFF2E4D4A), Color(0xFFD67B42), Color(0xFFF0C66B))
    "dv_cam_2001" -> listOf(Color(0xFF313A32), Color(0xFF757E65), Color(0xFFC4A573))
    "dslr_classic" -> listOf(Color(0xFF3C3028), Color(0xFF9A745B), Color(0xFFDFC4A8))
    "party_flash" -> listOf(Color(0xFF1E1B2E), Color(0xFF8C4B68), Color(0xFFF2C88B))
    "cinema_2383" -> listOf(Color(0xFF15333E), Color(0xFF3F6C74), Color(0xFFD69C68))
    "docu_neutral" -> listOf(Color(0xFF2E3035), Color(0xFF6E737D), Color(0xFFC5C7CC))
    "editorial_matte" -> listOf(Color(0xFF4A3E36), Color(0xFF9E8875), Color(0xFFDFCFC0))
    "neon_night" -> listOf(Color(0xFF121A3B), Color(0xFF4B398C), Color(0xFFC956A6))
    "leica_mono_bw" -> listOf(Color(0xFF09090A), Color(0xFF5E5E63), Color(0xFFF2F2F5))
    else -> listOf(Color(0xFF2A2114), Color(0xFF9E7128), GekkaColors.AccentAmber)
}
