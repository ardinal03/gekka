package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import com.aex.gekka.domain.model.PhotoCropTransform

/**
 * Applies non-destructive 90° rotation, zero-black-corner horizon straightening, and
 * orientation-aware aspect ratio center-cropping identically for both Photo Editor preview
 * and full-resolution export.
 */
internal object PhotoCropRenderer {

    fun applyIfNeeded(source: Bitmap, transform: PhotoCropTransform): Bitmap {
        val normalized = transform.normalized()
        if (normalized.isIdentity || source.isRecycled) return source

        val quarterTurns = normalized.normalizedQuarterTurns
        val straightenDeg = normalized.clampedStraightenDegrees
        val swapsAxes = quarterTurns == 1 || quarterTurns == 3

        val rotatedW = if (swapsAxes) source.height else source.width
        val rotatedH = if (swapsAxes) source.width else source.height
        val (outW, outH) = PhotoCropTransform.computeCenterCropBounds(
            width = rotatedW,
            height = rotatedH,
            aspect = normalized.aspect
        )
        val inscribedScale = PhotoCropTransform.computeInscribedScale(
            width = rotatedW,
            height = rotatedH,
            degrees = straightenDeg
        )

        val output = createBitmap(
            width = outW.coerceAtLeast(1),
            height = outH.coerceAtLeast(1),
            config = Bitmap.Config.ARGB_8888,
            hasAlpha = true,
            colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        )
        var succeeded = false
        return try {
            val canvas = Canvas(output)
            val matrix = Matrix().apply {
                postTranslate(-source.width / 2f, -source.height / 2f)
                if (normalized.flipHorizontal) {
                    postScale(-1f, 1f)
                }
                val totalDeg = quarterTurns * 90f + straightenDeg
                if (totalDeg != 0f) {
                    postRotate(totalDeg)
                }
                if (inscribedScale > 1.0001f) {
                    postScale(inscribedScale, inscribedScale)
                }
                postTranslate(outW / 2f, outH / 2f)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, matrix, paint)
            succeeded = true
            output
        } finally {
            if (!succeeded && !output.isRecycled) output.recycle()
        }
    }
}
