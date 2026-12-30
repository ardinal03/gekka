package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.CollageAspectRatio
import com.aex.gekka.domain.model.CollageLayoutType
import com.aex.gekka.domain.model.CollageSlotOffset
import com.aex.gekka.domain.model.CollageSpacing
import kotlin.math.roundToInt

/**
 * Pure JVM pixel rectangle used identically by Compose preview and Canvas full-res export.
 */
data class CollageRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

/**
 * Resolved pixel geometry for a Collage canvas, its photo slots, and optional editorial footer.
 */
data class CollageCanvasPlan(
    val canvasWidth: Int,
    val canvasHeight: Int,
    val slotRects: List<CollageRect>,
    val footerTopY: Float,
    val footerHeight: Float
)

/**
 * Deterministic, pure-JVM layout & center-crop pan math shared by live preview and JPEG export.
 */
object CollageLayoutCalculator {

    private const val FOOTER_RATIO = 0.068f
    private const val HERO_HEIGHT_SHARE = 0.60f

    fun computeDimensions(aspectRatio: CollageAspectRatio, maxLongEdgePx: Int): Pair<Int, Int> {
        val safeMax = maxLongEdgePx.coerceAtLeast(64)
        val w = aspectRatio.widthWeight.toFloat()
        val h = aspectRatio.heightWeight.toFloat()
        return if (w >= h) {
            safeMax to (safeMax * (h / w)).roundToInt().coerceAtLeast(64)
        } else {
            (safeMax * (w / h)).roundToInt().coerceAtLeast(64) to safeMax
        }
    }

    fun computePlan(
        canvasWidth: Int,
        canvasHeight: Int,
        layout: CollageLayoutType,
        spacing: CollageSpacing,
        showFooterStamp: Boolean
    ): CollageCanvasPlan {
        val safeW = canvasWidth.coerceAtLeast(64)
        val safeH = canvasHeight.coerceAtLeast(64)
        val shortEdge = minOf(safeW, safeH).toFloat()
        val margin = (shortEdge * spacing.marginRatio).coerceAtLeast(4f)
        val gap = (shortEdge * spacing.gapRatio).coerceAtLeast(2f)
        val footerHeight = if (showFooterStamp) (shortEdge * FOOTER_RATIO).coerceAtLeast(28f) else 0f

        val contentLeft = margin
        val contentTop = margin
        val contentRight = (safeW - margin).coerceAtLeast(contentLeft + 8f)
        val contentBottom = (safeH - margin - footerHeight).coerceAtLeast(contentTop + 8f)
        val contentW = contentRight - contentLeft
        val contentH = contentBottom - contentTop

        val slots = when (layout) {
            CollageLayoutType.DIPTYCH_SIDE -> {
                val cellW = (contentW - gap) * 0.5f
                listOf(
                    CollageRect(contentLeft, contentTop, contentLeft + cellW, contentBottom),
                    CollageRect(contentLeft + cellW + gap, contentTop, contentRight, contentBottom)
                )
            }

            CollageLayoutType.DIPTYCH_STACK -> {
                val cellH = (contentH - gap) * 0.5f
                listOf(
                    CollageRect(contentLeft, contentTop, contentRight, contentTop + cellH),
                    CollageRect(contentLeft, contentTop + cellH + gap, contentRight, contentBottom)
                )
            }

            CollageLayoutType.TRIPTYCH_STRIP -> {
                val cellH = (contentH - gap * 2f) / 3f
                listOf(
                    CollageRect(contentLeft, contentTop, contentRight, contentTop + cellH),
                    CollageRect(contentLeft, contentTop + cellH + gap, contentRight, contentTop + cellH * 2f + gap),
                    CollageRect(contentLeft, contentTop + (cellH + gap) * 2f, contentRight, contentBottom)
                )
            }

            CollageLayoutType.EDITORIAL_HERO_THREE -> {
                val heroH = (contentH - gap) * HERO_HEIGHT_SHARE
                val subTop = contentTop + heroH + gap
                val subW = (contentW - gap) * 0.5f
                listOf(
                    CollageRect(contentLeft, contentTop, contentRight, contentTop + heroH),
                    CollageRect(contentLeft, subTop, contentLeft + subW, contentBottom),
                    CollageRect(contentLeft + subW + gap, subTop, contentRight, contentBottom)
                )
            }
        }

        return CollageCanvasPlan(
            canvasWidth = safeW,
            canvasHeight = safeH,
            slotRects = slots,
            footerTopY = contentBottom,
            footerHeight = footerHeight
        )
    }

    /**
     * Computes the exact source bitmap crop rectangle (`ContentScale.Crop`) shifted by
     * [offset] (`-1f..+1f`) along whichever axis overflows the target slot aspect ratio.
     */
    fun computeCropSourceRect(
        bitmapWidth: Int,
        bitmapHeight: Int,
        slotWidth: Float,
        slotHeight: Float,
        offset: CollageSlotOffset
    ): CollageRect {
        val bw = bitmapWidth.coerceAtLeast(1).toFloat()
        val bh = bitmapHeight.coerceAtLeast(1).toFloat()
        val targetAspect = (slotWidth.coerceAtLeast(1f)) / (slotHeight.coerceAtLeast(1f))
        val sourceAspect = bw / bh
        val clamped = offset.clamped()

        return if (sourceAspect > targetAspect) {
            val cropW = (bh * targetAspect).coerceAtMost(bw)
            val maxShift = (bw - cropW) * 0.5f
            val left = (maxShift - clamped.offsetX * maxShift).coerceIn(0f, bw - cropW)
            CollageRect(left, 0f, left + cropW, bh)
        } else {
            val cropH = (bw / targetAspect).coerceAtMost(bh)
            val maxShift = (bh - cropH) * 0.5f
            val top = (maxShift - clamped.offsetY * maxShift).coerceIn(0f, bh - cropH)
            CollageRect(0f, top, bw, top + cropH)
        }
    }
}
