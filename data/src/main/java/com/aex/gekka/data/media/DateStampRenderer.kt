package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.aex.gekka.domain.model.GekkaConstants.OpticalFx
import kotlin.math.min

/**
 * Renders an authentic 90s/2000s quartz-back retro LED date stamp (`'YY MM DD`) using layered
 * phosphor outer halo, amber body, and warm-gold LED core at the upright bottom-right corner.
 * Applied strictly BEFORE [SignatureFrameRenderer] so Date Stamp & Signature Frame stay independent.
 */
public object DateStampRenderer {

    @Volatile
    public var customDateTypeface: Typeface? = null

    public fun applyIfEnabled(source: Bitmap, dateStampText: String?): Bitmap {
        if (source.isRecycled) return source
        val text = dateStampText?.trim()?.takeIf { it.isNotEmpty() } ?: return source
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source

        var succeeded = false
        return try {
            val minEdge = min(mutable.width, mutable.height).coerceAtLeast(1)
            val textSizePx = (minEdge * OpticalFx.DATE_STAMP_TEXT_SIZE_RATIO)
                .coerceAtLeast(OpticalFx.DATE_STAMP_MIN_TEXT_SIZE_PX)
            val marginX = (minEdge * OpticalFx.DATE_STAMP_MARGIN_RATIO)
                .coerceAtLeast(OpticalFx.DATE_STAMP_MIN_MARGIN_PX)
            val marginY = marginX * 0.92f
            val dateTypeface = customDateTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

            val canvas = Canvas(mutable)
            val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = dateTypeface
                textSize = textSizePx
                letterSpacing = 0.10f
                textAlign = Paint.Align.RIGHT
                color = OpticalFx.DATE_STAMP_OUTER_GLOW_ARGB
                setShadowLayer(textSizePx * 0.48f, 0f, 0f, OpticalFx.DATE_STAMP_OUTER_GLOW_ARGB)
            }
            val midAmberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = dateTypeface
                textSize = textSizePx
                letterSpacing = 0.10f
                textAlign = Paint.Align.RIGHT
                color = OpticalFx.DATE_STAMP_COLOR_ARGB
                setShadowLayer(textSizePx * 0.22f, 0f, 0f, OpticalFx.DATE_STAMP_GLOW_ARGB)
            }
            val ledCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = dateTypeface
                textSize = textSizePx
                letterSpacing = 0.10f
                textAlign = Paint.Align.RIGHT
                color = OpticalFx.DATE_STAMP_CORE_ARGB
                alpha = 215
            }

            val x = mutable.width - marginX
            val y = mutable.height - marginY
            canvas.drawText(text, x, y, outerHaloPaint)
            canvas.drawText(text, x, y, midAmberPaint)
            canvas.drawText(text, x, y, ledCorePaint)
            succeeded = true
            mutable
        } finally {
            if (!succeeded && !mutable.isRecycled) mutable.recycle()
        }
    }
}
