package com.aex.noctis.domain.camera

data class CenterCropScale(
    val scaleU: Float,
    val scaleV: Float
)

data class PixelCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Pure aspect-ratio center-crop math for OpenGL texture coordinates.
 * Ensures a 4:3 or 16:9 camera buffer renders cleanly on 19.5:9 S25 Ultra,
 * square Galaxy Z Fold inner screens, and 9:16 4K video without stretching or distortion.
 */
object AspectRatioCropMath {

    fun computeCenterCropScale(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): CenterCropScale {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            return CenterCropScale(scaleU = 1.0f, scaleV = 1.0f)
        }
        val sw = sourceWidth.toFloat()
        val sh = sourceHeight.toFloat()
        val tw = targetWidth.toFloat()
        val th = targetHeight.toFloat()

        val sourceAspect = sw / sh
        val targetAspect = tw / th

        return if (sourceAspect > targetAspect) {
            // Source is wider than target -> crop horizontally (shrink U span around 0.5)
            CenterCropScale(scaleU = (targetAspect / sourceAspect).coerceIn(0.1f, 1.0f), scaleV = 1.0f)
        } else if (targetAspect > sourceAspect) {
            // Source is taller than target -> crop vertically (shrink V span around 0.5)
            CenterCropScale(scaleU = 1.0f, scaleV = (sourceAspect / targetAspect).coerceIn(0.1f, 1.0f))
        } else {
            CenterCropScale(scaleU = 1.0f, scaleV = 1.0f)
        }
    }

    /**
     * Computes upright JPEG orientation degrees from sensor mount angle and clockwise physical
     * device orientation degrees (as emitted by Android's `OrientationEventListener`).
     */
    fun computeJpegOrientation(
        sensorOrientationDegrees: Int,
        deviceRotationDegrees: Int,
        isFrontFacing: Boolean
    ): Int {
        val normalizedSensor = ((sensorOrientationDegrees % 360) + 360) % 360
        val normalizedDevice = ((deviceRotationDegrees % 360) + 360) % 360
        val raw = if (isFrontFacing) {
            (normalizedSensor - normalizedDevice + 360) % 360
        } else {
            (normalizedSensor + normalizedDevice) % 360
        }
        return (((raw + 45) / 90) * 90) % 360
    }

    /**
     * Computes an orientation-aware pixel center-crop rectangle for captured still photos.
     * - `portraitTargetAspect` is `w / h` in portrait (e.g., `3/4 = 0.75`, `9/16 = 0.5625`, `1/1 = 1.0`).
     * - When the decoded photo is landscape (`srcWidth > srcHeight`), the target aspect is inverted
     *   (`4/3`, `16/9`, `1/1`) so landscape shots crop naturally without vertical letterboxing.
     */
    fun computeStillCropRect(
        srcWidth: Int,
        srcHeight: Int,
        portraitTargetAspect: Float
    ): PixelCropRect {
        if (srcWidth <= 0 || srcHeight <= 0 || !portraitTargetAspect.isFinite() || portraitTargetAspect <= 0f) {
            return PixelCropRect(0, 0, srcWidth.coerceAtLeast(0), srcHeight.coerceAtLeast(0))
        }
        val effectiveTarget = if (srcWidth > srcHeight && portraitTargetAspect < 1f) {
            1f / portraitTargetAspect
        } else {
            portraitTargetAspect
        }
        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        if (kotlin.math.abs(srcAspect - effectiveTarget) < 0.015f) {
            return PixelCropRect(0, 0, srcWidth, srcHeight)
        }
        return if (srcAspect > effectiveTarget) {
            val cropW = (srcHeight * effectiveTarget).toInt().coerceIn(1, srcWidth)
            val left = ((srcWidth - cropW) / 2).coerceAtLeast(0)
            PixelCropRect(left = left, top = 0, width = cropW, height = srcHeight)
        } else {
            val cropH = (srcWidth / effectiveTarget).toInt().coerceIn(1, srcHeight)
            val top = ((srcHeight - cropH) / 2).coerceAtLeast(0)
            PixelCropRect(left = 0, top = top, width = srcWidth, height = cropH)
        }
    }
}
