package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.aex.gekka.domain.model.GekkaConstants.SignatureFrame
import com.aex.gekka.domain.model.GekkaPalette
import com.aex.gekka.domain.preset.SignatureFrameLayout
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Dedicated Canvas drawers for Gekka's `POLAROID` instant paper print and `FILM_35MM`
 * negative sprocket strip styles, keeping [SignatureFrameRenderer] focused and SRP-clean.
 */
internal object PolaroidAndFilmFrameDrawer {

    fun drawPolaroid(
        canvas: Canvas,
        source: Bitmap,
        layout: SignatureFrameLayout,
        regularTypeface: Typeface?
    ) {
        canvas.drawColor(GekkaPalette.FRAME_BG_POLAROID.toInt())

        val left = layout.photoOffsetX.toFloat()
        val top = layout.photoOffsetY.toFloat()
        val right = left + source.width.toFloat()
        val bottom = top + source.height.toFloat()

        // Subtle recessed paper lip so the instant print feels physically seated inside cream stock.
        val recessStroke = max(2f, layout.photoOffsetX * 0.045f)
        val recessPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = recessStroke
            color = 0x1F000000
        }
        canvas.drawRect(left - recessStroke * 0.5f, top - recessStroke * 0.5f, right + recessStroke * 0.5f, bottom + recessStroke * 0.5f, recessPaint)
        canvas.drawBitmap(source, left, top, null)

        val chinTop = bottom
        val chinCenterY = chinTop + layout.bottomBarHeight * 0.54f
        val textSize = max(SignatureFrame.MIN_TEXT_SIZE_PX * 0.85f, layout.bottomBarHeight * 0.145f)
        val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GekkaPalette.FRAME_POLAROID_TEXT.toInt()
            this.textSize = textSize
            typeface = regularTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        val maxWidth = (source.width.toFloat() * 0.88f).coerceAtLeast(1f)
        val caption = TextUtils.ellipsize(layout.rightText, captionPaint, maxWidth, TextUtils.TruncateAt.END).toString()
        if (caption.isNotEmpty()) {
            canvas.drawText(caption, layout.outputWidth * 0.5f, chinCenterY, captionPaint)
        }
    }

    fun drawFilm35mm(
        canvas: Canvas,
        source: Bitmap,
        layout: SignatureFrameLayout,
        boldTypeface: Typeface?,
        regularTypeface: Typeface?
    ) {
        canvas.drawColor(GekkaPalette.FRAME_BG_FILM.toInt())

        val left = layout.photoOffsetX.toFloat()
        val top = layout.photoOffsetY.toFloat()
        val right = left + source.width.toFloat()
        val bottom = top + source.height.toFloat()

        canvas.drawBitmap(source, left, top, null)

        // Subtle warm-amber negative gate outline around the frame.
        val gatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, layout.photoOffsetX * 0.05f)
            color = 0x33D99A38
        }
        canvas.drawRect(left, top, right, bottom, gatePaint)

        // Draw evenly spaced 35mm sprocket perforations on top & bottom rails.
        val railH = layout.photoOffsetY.toFloat()
        val holeH = railH * 0.36f
        val holeW = holeH * 0.72f
        val holeRadius = holeW * 0.22f
        val holePitch = holeW * 2.15f
        val usableWidth = layout.outputWidth.toFloat() - holeW * 1.4f
        val holeCount = (usableWidth / holePitch).roundToInt().coerceIn(5, 18)
        val actualStep = if (holeCount > 1) usableWidth / (holeCount - 1) else usableWidth
        val startX = (layout.outputWidth - actualStep * (holeCount - 1)) * 0.5f - holeW * 0.5f

        val sprocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GekkaPalette.FRAME_FILM_SPROCKET.toInt()
            style = Paint.Style.FILL
        }
        val topHoleY = railH * 0.16f
        val bottomHoleY = bottom + railH - topHoleY - holeH
        val holeRect = RectF()
        for (i in 0 until holeCount) {
            val hx = startX + i * actualStep
            holeRect.set(hx, topHoleY, hx + holeW, topHoleY + holeH)
            canvas.drawRoundRect(holeRect, holeRadius, holeRadius, sprocketPaint)
            holeRect.set(hx, bottomHoleY, hx + holeW, bottomHoleY + holeH)
            canvas.drawRoundRect(holeRect, holeRadius, holeRadius, sprocketPaint)
        }

        // Authentic warm amber film edge rebate typography tucked inside inner rail strips.
        val edgeTextSize = max(SignatureFrame.MIN_SCALED_TEXT_SIZE_PX, railH * 0.20f)
        val topMarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GekkaPalette.FRAME_FILM_EDGE_MARK.toInt()
            textSize = edgeTextSize
            typeface = boldTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.16f
            textAlign = Paint.Align.LEFT
        }
        val bottomMarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GekkaPalette.FRAME_FILM_EDGE_MARK.toInt()
            textSize = edgeTextSize * 0.94f
            typeface = regularTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
        }

        val edgeMarginX = left + max(SignatureFrame.MIN_INNER_MARGIN_PX, railH * 0.12f)
        val maxTextWidth = (source.width.toFloat() * 0.85f).coerceAtLeast(1f)
        val topBaselineY = top - railH * 0.15f
        val bottomBaselineY = bottom + railH * 0.34f

        if (layout.leftText.isNotEmpty()) {
            val topLabel = TextUtils.ellipsize(layout.leftText, topMarkPaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(topLabel, edgeMarginX, topBaselineY, topMarkPaint)
        }
        if (layout.rightText.isNotEmpty()) {
            val bottomLabel = TextUtils.ellipsize(layout.rightText, bottomMarkPaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(bottomLabel, right - (edgeMarginX - left), bottomBaselineY, bottomMarkPaint)
        }
    }
}
