package com.aex.noctis.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.aex.noctis.domain.model.NoctisConstants.OpticalFx
import kotlin.math.min

/**
 * Renders a retro 90s/2000s amber-orange monospace date stamp (`'YY MM DD`) with warm glow
 * at the upright bottom-right corner of both portrait and landscape bitmaps.
 * Applied strictly BEFORE [SignatureFrameRenderer] so Date Stamp & Signature Frame stay independent.
 */
object DateStampRenderer {

    @Volatile
    var customDateTypeface: Typeface? = null

    fun applyIfEnabled(source: Bitmap, dateStampText: String?): Bitmap {
        val text = dateStampText?.trim()?.takeIf { it.isNotEmpty() } ?: return source
        val mutable = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        }

        val minEdge = min(mutable.width, mutable.height).coerceAtLeast(1)
        val textSizePx = (minEdge * OpticalFx.DATE_STAMP_TEXT_SIZE_RATIO)
            .coerceAtLeast(OpticalFx.DATE_STAMP_MIN_TEXT_SIZE_PX)
        val marginX = (minEdge * OpticalFx.DATE_STAMP_MARGIN_RATIO)
            .coerceAtLeast(OpticalFx.DATE_STAMP_MIN_MARGIN_PX)
        val marginY = marginX * 0.92f

        val canvas = Canvas(mutable)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = customDateTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = textSizePx
            letterSpacing = 0.08f
            textAlign = Paint.Align.RIGHT
            color = OpticalFx.DATE_STAMP_COLOR_ARGB
            setShadowLayer(textSizePx * 0.28f, 0f, 0f, OpticalFx.DATE_STAMP_GLOW_ARGB)
        }
        val corePaint = Paint(glowPaint).apply {
            clearShadowLayer()
            color = OpticalFx.DATE_STAMP_COLOR_ARGB
        }

        val x = mutable.width - marginX
        val y = mutable.height - marginY
        canvas.drawText(text, x, y, glowPaint)
        canvas.drawText(text, x, y, corePaint)
        return mutable
    }
}
