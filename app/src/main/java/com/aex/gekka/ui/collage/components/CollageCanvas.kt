package com.aex.gekka.ui.collage.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.GekkaConstants.Brand
import com.aex.gekka.domain.preset.CollageLayoutCalculator
import com.aex.gekka.ui.theme.GekkaColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive 1:1 WYSIWYG Editorial Collage canvas matching [CollageLayoutCalculator].
 * Supports tap-to-pick/replace and smooth 1-finger pan reframing inside every filled slot.
 */
@Composable
internal fun CollageCanvas(
    spec: CollageSpec,
    displayBitmaps: List<Bitmap?>,
    activePresetName: String?,
    onSlotClick: (Int) -> Unit,
    onSlotDrag: (slotIndex: Int, deltaNormX: Float, deltaNormY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val paperBg = Color(spec.paper.bgArgb)
    val rimColor = Color(spec.paper.rimArgb)
    val textColor = Color(spec.paper.textArgb)
    val emptySlotFill = if (spec.paper.bgArgb == 0xFF0B0B0DL) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }

    val footerLabel = remember(activePresetName) {
        buildString {
            if (!activePresetName.isNullOrBlank()) {
                append(activePresetName.trim().uppercase(Locale.US))
                append(Brand.FRAME_SEPARATOR)
            }
            append(Brand.FRAME_BRAND_MARK)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        val maxW = with(density) { maxWidth.toPx() }.coerceAtLeast(64f)
        val maxH = with(density) { maxHeight.toPx() }.coerceAtLeast(64f)
        val targetAspect = spec.aspectRatio.widthWeight.toFloat() / spec.aspectRatio.heightWeight.toFloat()
        val containerAspect = maxW / maxH
        val (canvasW, canvasH) = if (containerAspect > targetAspect) {
            (maxH * targetAspect).roundToInt() to maxH.roundToInt()
        } else {
            maxW.roundToInt() to (maxW / targetAspect).roundToInt()
        }

        val plan = remember(canvasW, canvasH, spec.layout, spec.spacing, spec.showFooterStamp) {
            CollageLayoutCalculator.computePlan(
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                layout = spec.layout,
                spacing = spec.spacing,
                showFooterStamp = spec.showFooterStamp
            )
        }
        val offsets = spec.activeSlotOffsets

        Box(
            modifier = Modifier
                .width(with(density) { plan.canvasWidth.toDp() })
                .height(with(density) { plan.canvasHeight.toDp() })
                .background(paperBg)
        ) {
            plan.slotRects.forEachIndexed { index, rect ->
                val bmp = displayBitmaps.getOrNull(index)
                val slotOffset = offsets[index]
                val slotWidthDp = with(density) { rect.width.toDp() }
                val slotHeightDp = with(density) { rect.height.toDp() }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                        .width(slotWidthDp)
                        .height(slotHeightDp)
                        .background(if (bmp == null) emptySlotFill else Color.Transparent)
                        .border(0.75.dp, rimColor, RectangleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSlotClick(index) }
                        )
                        .pointerInput(index, bmp, rect.width, rect.height) {
                            if (bmp == null) return@pointerInput
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val normDx = (dragAmount.x / rect.width.coerceAtLeast(1f)) * 2.2f
                                val normDy = (dragAmount.y / rect.height.coerceAtLeast(1f)) * 2.2f
                                onSlotDrag(index, normDx, normDy)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null && !bmp.isRecycled) {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val crop = CollageLayoutCalculator.computeCropSourceRect(
                                bitmapWidth = bmp.width,
                                bitmapHeight = bmp.height,
                                slotWidth = size.width,
                                slotHeight = size.height,
                                offset = slotOffset
                            )
                            drawImage(
                                image = imageBitmap,
                                srcOffset = IntOffset(
                                    crop.left.roundToInt().coerceIn(0, bmp.width - 1),
                                    crop.top.roundToInt().coerceIn(0, bmp.height - 1)
                                ),
                                srcSize = IntSize(
                                    crop.width.roundToInt().coerceIn(1, bmp.width),
                                    crop.height.roundToInt().coerceIn(1, bmp.height)
                                ),
                                dstSize = IntSize(
                                    size.width.roundToInt().coerceAtLeast(1),
                                    size.height.roundToInt().coerceAtLeast(1)
                                ),
                                filterQuality = FilterQuality.Medium
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(GekkaColors.AccentAmber.copy(alpha = 0.18f))
                                    .border(1.dp, GekkaColors.AccentAmber.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.collage_add_photo),
                                    tint = GekkaColors.AccentAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.collage_slot_label, index + 1),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = textColor.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            if (spec.showFooterStamp && plan.footerHeight > 0f) {
                Row(
                    modifier = Modifier
                        .offset { IntOffset(0, plan.footerTopY.roundToInt()) }
                        .width(with(density) { plan.canvasWidth.toDp() })
                        .height(with(density) { plan.footerHeight.toDp() })
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(GekkaColors.AccentAmber)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = footerLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
