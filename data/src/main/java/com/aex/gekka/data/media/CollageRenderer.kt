package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.GekkaPalette
import com.aex.gekka.domain.preset.CollageLayoutCalculator
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Canvas renderer composing 2–3 bitmaps into a crisp editorial Diptych or Triptych JPEG.
 * Shares exact geometry and pan-crop math with Compose preview via [CollageLayoutCalculator].
 */
object CollageRenderer {

    fun render(
        spec: CollageSpec,
        slotBitmaps: List<Bitmap?>,
        footerLabel: String,
        maxLongEdgePx: Int
    ): Bitmap {
        val (outW, outH) = CollageLayoutCalculator.computeDimensions(spec.aspectRatio, maxLongEdgePx)
        val plan = CollageLayoutCalculator.computePlan(
            canvasWidth = outW,
            canvasHeight = outH,
            layout = spec.layout,
            spacing = spec.spacing,
            showFooterStamp = spec.showFooterStamp
        )
        val output = createBitmap(plan.canvasWidth, plan.canvasHeight, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(output)
            canvas.drawColor(spec.paper.bgArgb.toInt())

            val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, minOf(outW, outH) * 0.0012f)
                color = spec.paper.rimArgb.toInt()
            }
            val offsets = spec.activeSlotOffsets
            val srcRect = Rect()
            val dstRect = RectF()

            plan.slotRects.forEachIndexed { index, slotRect ->
                val bmp = slotBitmaps.getOrNull(index)
                dstRect.set(slotRect.left, slotRect.top, slotRect.right, slotRect.bottom)
                if (bmp != null && !bmp.isRecycled) {
                    val crop = CollageLayoutCalculator.computeCropSourceRect(
                        bitmapWidth = bmp.width,
                        bitmapHeight = bmp.height,
                        slotWidth = slotRect.width,
                        slotHeight = slotRect.height,
                        offset = offsets[index]
                    )
                    srcRect.set(
                        crop.left.roundToInt().coerceIn(0, bmp.width - 1),
                        crop.top.roundToInt().coerceIn(0, bmp.height - 1),
                        crop.right.roundToInt().coerceIn(1, bmp.width),
                        crop.bottom.roundToInt().coerceIn(1, bmp.height)
                    )
                    canvas.drawBitmap(bmp, srcRect, dstRect, imagePaint)
                }
                canvas.drawRect(dstRect, rimPaint)
            }

            if (spec.showFooterStamp && plan.footerHeight > 0f && footerLabel.isNotBlank()) {
                drawEditorialFooter(canvas, plan.canvasWidth, plan.footerTopY, plan.footerHeight, spec, footerLabel)
            }
            output
        } catch (t: Throwable) {
            if (!output.isRecycled) output.recycle()
            throw t
        }
    }

    private fun drawEditorialFooter(
        canvas: Canvas,
        canvasWidth: Int,
        footerTopY: Float,
        footerHeight: Float,
        spec: CollageSpec,
        footerLabel: String
    ) {
        val textSize = max(14f, footerHeight * 0.30f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.paper.textArgb.toInt()
            this.textSize = textSize
            typeface = SignatureFrameRenderer.customBoldTypeface
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
            textAlign = Paint.Align.LEFT
        }
        val dotRadius = textSize * 0.22f
        val dotGap = dotRadius * 2.6f
        val maxTextW = (canvasWidth * 0.82f - dotRadius * 2f - dotGap).coerceAtLeast(1f)
        val ellipsized = TextUtils.ellipsize(footerLabel, textPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        val textW = textPaint.measureText(ellipsized)
        val totalW = dotRadius * 2f + dotGap + textW
        val startX = (canvasWidth - totalW) * 0.5f
        val baselineY = footerTopY + footerHeight * 0.64f

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GekkaPalette.ACCENT_AMBER.toInt()
        }
        canvas.drawCircle(startX + dotRadius, baselineY - textSize * 0.30f, dotRadius, dotPaint)
        canvas.drawText(ellipsized, startX + dotRadius * 2f + dotGap, baselineY, textPaint)
    }
}
