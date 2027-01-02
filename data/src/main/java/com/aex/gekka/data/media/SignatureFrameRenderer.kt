package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import com.aex.gekka.domain.model.GekkaConstants.SignatureFrame
import com.aex.gekka.domain.model.GekkaPalette
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.preset.SignatureFrameLayout
import kotlin.math.max

/**
 * Renders an optional Leica/Hasselblad-inspired minimalist editorial frame around a graded photo.
 * Auto-scales typography on narrow/tall aspect ratios so left & right metadata never collide.
 */
public object SignatureFrameRenderer {

    @Volatile
    public var customBoldTypeface: Typeface? = null

    @Volatile
    public var customRegularTypeface: Typeface? = null

    public fun applyIfEnabled(
        source: Bitmap,
        config: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String
    ): Bitmap {
        if (!config.enabled || source.isRecycled) return source

        val layout = SignatureFrameLayout.compute(
            photoWidth = source.width,
            photoHeight = source.height,
            config = config,
            deviceMarketingName = deviceMarketingName,
            presetName = presetName
        )

        val framed = createBitmap(
            width = layout.outputWidth,
            height = layout.outputHeight,
            config = Bitmap.Config.ARGB_8888,
            hasAlpha = true,
            colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        )
        var succeeded = false
        return try {
            val canvas = Canvas(framed)
            when (config.style) {
                SignatureFrameStyle.POLAROID -> {
                    PolaroidAndFilmFrameDrawer.drawPolaroid(canvas, source, layout, customRegularTypeface)
                    succeeded = true
                    return framed
                }
                SignatureFrameStyle.FILM_35MM -> {
                    PolaroidAndFilmFrameDrawer.drawFilm35mm(
                        canvas = canvas,
                        source = source,
                        layout = layout,
                        boldTypeface = customBoldTypeface,
                        regularTypeface = customRegularTypeface
                    )
                    succeeded = true
                    return framed
                }
                SignatureFrameStyle.CLEAN_WHITE,
                SignatureFrameStyle.MATTE_BLACK -> Unit
            }

            val isWhite = config.style == SignatureFrameStyle.CLEAN_WHITE
            val bgColor = (if (isWhite) GekkaPalette.FRAME_BG_WHITE else GekkaPalette.FRAME_BG_MATTE_BLACK).toInt()
            val primaryTextColor = (
                if (isWhite) GekkaPalette.FRAME_PRIMARY_LIGHT_BG else GekkaPalette.FRAME_PRIMARY_DARK_BG
                ).toInt()
            val secondaryTextColor = (
                if (isWhite) GekkaPalette.FRAME_SECONDARY_LIGHT_BG else GekkaPalette.FRAME_SECONDARY_DARK_BG
                ).toInt()

            canvas.drawColor(bgColor)
            canvas.drawBitmap(source, layout.photoOffsetX.toFloat(), layout.photoOffsetY.toFloat(), null)

            // Crisp hairline edge framing the photograph so bright skies stay defined on Clean White
            // and dark night edges stay cleanly separated on Matte Black.
            val photoRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, layout.photoOffsetX * 0.03f)
                color = if (isWhite) 0x18000000 else 0x22FFFFFF
            }
            val leftEdge = layout.photoOffsetX.toFloat()
            val topEdge = layout.photoOffsetY.toFloat()
            canvas.drawRect(
                leftEdge,
                topEdge,
                leftEdge + source.width.toFloat(),
                topEdge + source.height.toFloat(),
                photoRimPaint
            )

            val barTop = (layout.photoOffsetY + source.height).toFloat()
            val barCenterY = barTop + layout.bottomBarHeight * SignatureFrame.BAR_TEXT_BASELINE_RATIO
            var textSizePx = max(SignatureFrame.MIN_TEXT_SIZE_PX, layout.bottomBarHeight * SignatureFrame.TEXT_SIZE_RATIO)
            val marginX = layout.photoOffsetX.toFloat() +
                max(SignatureFrame.MIN_INNER_MARGIN_PX, layout.bottomBarHeight * SignatureFrame.INNER_MARGIN_RATIO)

            val leftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryTextColor
                textSize = textSizePx
                typeface = customBoldTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = SignatureFrame.LEFT_LETTER_SPACING
                textAlign = Paint.Align.LEFT
            }

            val rightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryTextColor
                textSize = textSizePx * SignatureFrame.RIGHT_TEXT_SCALE
                typeface = customRegularTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                letterSpacing = SignatureFrame.RIGHT_LETTER_SPACING
                textAlign = Paint.Align.RIGHT
            }

            val availableWidth = (layout.outputWidth.toFloat() - marginX * 2f).coerceAtLeast(1f)
            val scaledGapPx = max(SignatureFrame.MIN_TEXT_GAP_PX, textSizePx * 1.5f)
            val dotFootprint = if (layout.leftText.isNotEmpty()) {
                textSizePx * SignatureFrame.DOT_RADIUS_RATIO * (1f + SignatureFrame.DOT_GAP_MULTIPLIER)
            } else {
                0f
            }
            val measuredTotal = dotFootprint +
                leftPaint.measureText(layout.leftText) +
                rightPaint.measureText(layout.rightText) +
                scaledGapPx
            if (measuredTotal > availableWidth) {
                val fitScale = (availableWidth / measuredTotal).coerceIn(0.35f, 1f)
                textSizePx = max(SignatureFrame.MIN_SCALED_TEXT_SIZE_PX, textSizePx * fitScale)
                leftPaint.textSize = textSizePx
                rightPaint.textSize = textSizePx * SignatureFrame.RIGHT_TEXT_SCALE
            }

            val finalGap = max(SignatureFrame.MIN_TEXT_GAP_PX, textSizePx * 1.5f)
            val finalDotFootprint = if (layout.leftText.isNotEmpty()) {
                textSizePx * SignatureFrame.DOT_RADIUS_RATIO * (1f + SignatureFrame.DOT_GAP_MULTIPLIER)
            } else {
                0f
            }
            val leftBudget = if (layout.rightText.isEmpty()) {
                (availableWidth - finalDotFootprint).coerceAtLeast(1f)
            } else {
                (availableWidth * 0.48f - finalDotFootprint).coerceAtLeast(1f)
            }
            val leftTextToDraw = if (layout.leftText.isNotEmpty()) {
                TextUtils.ellipsize(layout.leftText, leftPaint, leftBudget, TextUtils.TruncateAt.END).toString()
            } else {
                ""
            }
            val usedLeft = if (leftTextToDraw.isNotEmpty()) {
                finalDotFootprint + leftPaint.measureText(leftTextToDraw) + finalGap
            } else {
                0f
            }
            val rightBudget = (availableWidth - usedLeft).coerceAtLeast(1f)
            val rightTextToDraw = if (layout.rightText.isNotEmpty()) {
                TextUtils.ellipsize(layout.rightText, rightPaint, rightBudget, TextUtils.TruncateAt.END).toString()
            } else {
                ""
            }

            if (leftTextToDraw.isNotEmpty()) {
                val dotRadius = textSizePx * SignatureFrame.DOT_RADIUS_RATIO
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GekkaPalette.ACCENT_AMBER.toInt() }
                val dotCx = marginX + dotRadius
                val dotCy = barCenterY - textSizePx * SignatureFrame.DOT_OFFSET_Y_RATIO
                canvas.drawCircle(dotCx, dotCy, dotRadius, dotPaint)
                canvas.drawText(leftTextToDraw, dotCx + dotRadius * SignatureFrame.DOT_GAP_MULTIPLIER, barCenterY, leftPaint)
            }

            if (rightTextToDraw.isNotEmpty()) {
                canvas.drawText(
                    rightTextToDraw,
                    layout.outputWidth.toFloat() - marginX,
                    barCenterY,
                    rightPaint
                )
            }

            succeeded = true
            framed
        } finally {
            if (!succeeded && !framed.isRecycled) framed.recycle()
        }
    }
}
