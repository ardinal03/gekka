package com.aex.gekka.domain.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Simple beginner-friendly crop aspect presets for Photo Editor (`Potong` / `Crop`).
 * Portrait ratios automatically invert when applied to landscape photos so framing always feels natural.
 */
enum class EditorCropAspect(val portraitWidthOverHeight: Float?) {
    ORIGINAL(null),
    RATIO_4_3(3f / 4f),
    RATIO_3_2(2f / 3f),
    RATIO_1_1(1f),
    RATIO_16_9(9f / 16f)
}

/**
 * Non-destructive geometric crop, 90° rotation, and horizon straightening state for Photo Editor.
 */
data class PhotoCropTransform(
    val quarterTurns: Int = 0,
    val straightenDegrees: Float = 0f,
    val aspect: EditorCropAspect = EditorCropAspect.ORIGINAL,
    val flipHorizontal: Boolean = false
) {
    val normalizedQuarterTurns: Int
        get() = ((quarterTurns % 4) + 4) % 4

    val clampedStraightenDegrees: Float
        get() = if (straightenDegrees.isFinite()) {
            straightenDegrees.coerceIn(MIN_STRAIGHTEN_DEG, MAX_STRAIGHTEN_DEG)
        } else {
            0f
        }

    val isIdentity: Boolean
        get() = normalizedQuarterTurns == 0 &&
            !flipHorizontal &&
            abs(clampedStraightenDegrees) < STRAIGHTEN_EPSILON &&
            aspect == EditorCropAspect.ORIGINAL

    fun normalized(): PhotoCropTransform = PhotoCropTransform(
        quarterTurns = normalizedQuarterTurns,
        straightenDegrees = if (abs(clampedStraightenDegrees) < STRAIGHTEN_EPSILON) 0f else clampedStraightenDegrees,
        aspect = aspect,
        flipHorizontal = flipHorizontal
    )

    fun rotatedClockwise(): PhotoCropTransform =
        copy(quarterTurns = (normalizedQuarterTurns + 1) % 4)

    /**
     * Flips the photo horizontally in **screen space** regardless of prior 90° rotations
     * (D4 dihedral group identity: horizontal mirror after an odd quarter-turn equals
     * flipping pre-rotation + adding 180°).
     */
    fun flippedHorizontally(): PhotoCropTransform {
        val turns = normalizedQuarterTurns
        val nextTurns = if (turns % 2 == 1) (turns + 2) % 4 else turns
        val nextStraighten = if (abs(clampedStraightenDegrees) < STRAIGHTEN_EPSILON) {
            0f
        } else {
            -clampedStraightenDegrees
        }
        return copy(
            quarterTurns = nextTurns,
            straightenDegrees = nextStraighten,
            flipHorizontal = !flipHorizontal
        )
    }

    companion object {
        const val MIN_STRAIGHTEN_DEG = -45f
        const val MAX_STRAIGHTEN_DEG = 45f
        private const val STRAIGHTEN_EPSILON = 0.05f

        val IDENTITY = PhotoCropTransform()

        /**
         * Computes the minimal zoom scale (>= 1.0) required when rotating an image of size
         * ([width], [height]) by [degrees] so the inscribed frame contains ZERO black corners.
         */
        fun computeInscribedScale(width: Int, height: Int, degrees: Float): Float {
            if (width <= 0 || height <= 0 || !degrees.isFinite()) return 1f
            val absDeg = abs(degrees)
            if (absDeg < STRAIGHTEN_EPSILON) return 1f
            val rad = absDeg * (PI / 180.0)
            val c = abs(cos(rad))
            val s = abs(sin(rad))
            val w = width.toDouble()
            val h = height.toDouble()
            val scaleW = (w * c + h * s) / w
            val scaleH = (h * c + w * s) / h
            return max(1.0, max(scaleW, scaleH)).toFloat()
        }

        /**
         * Computes orientation-aware center crop dimensions matching [aspect] inside ([width], [height]).
         */
        fun computeCenterCropBounds(
            width: Int,
            height: Int,
            aspect: EditorCropAspect
        ): Pair<Int, Int> {
            val baseRatio = aspect.portraitWidthOverHeight ?: return width to height
            if (width <= 0 || height <= 0) return width to height
            val targetRatio = if (width >= height && baseRatio < 1f) {
                1f / baseRatio
            } else {
                baseRatio
            }
            val currentRatio = width.toFloat() / height.toFloat()
            return if (currentRatio > targetRatio) {
                val croppedW = (height * targetRatio).roundToInt().coerceIn(1, width)
                croppedW to height
            } else {
                val croppedH = (width / targetRatio).roundToInt().coerceIn(1, height)
                width to croppedH
            }
        }
    }
}
