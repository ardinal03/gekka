package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.GekkaConstants.Brand
import com.aex.gekka.domain.model.GekkaConstants.SignatureFrame
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure layout calculator for Gekka's 4-style Signature Frame (`Putih`, `Hitam`, `Polaroid`, `Film 35mm`).
 */
data class SignatureFrameLayout(
    val outputWidth: Int,
    val outputHeight: Int,
    val photoOffsetX: Int,
    val photoOffsetY: Int,
    val bottomBarHeight: Int,
    val leftText: String,
    val rightText: String
) {
    companion object {
        const val MAX_PHOTO_DIMENSION_PX: Int = 65_536
        private const val MAX_LABEL_LENGTH: Int = 48

        private fun sanitizeLabel(raw: String): String {
            val cleaned = buildString(raw.length.coerceAtMost(MAX_LABEL_LENGTH)) {
                for (ch in raw) {
                    if (ch !in '\u0000'..'\u001F' && ch != '\u007F') {
                        append(ch)
                        if (length >= MAX_LABEL_LENGTH) break
                    }
                }
            }
            return cleaned.trim().uppercase(Locale.US)
        }

        fun compute(
            photoWidth: Int,
            photoHeight: Int,
            config: SignatureFrameConfig,
            deviceMarketingName: String,
            presetName: String
        ): SignatureFrameLayout {
            val safeW = photoWidth.coerceIn(1, MAX_PHOTO_DIMENSION_PX)
            val safeH = photoHeight.coerceIn(1, MAX_PHOTO_DIMENSION_PX)
            if (!config.enabled) {
                return SignatureFrameLayout(
                    outputWidth = safeW,
                    outputHeight = safeH,
                    photoOffsetX = 0,
                    photoOffsetY = 0,
                    bottomBarHeight = 0,
                    leftText = "",
                    rightText = ""
                )
            }

            val shortEdge = minOf(safeW, safeH)
            val presetUpper = if (config.showPresetName && presetName.isNotBlank()) {
                sanitizeLabel(presetName)
            } else {
                ""
            }

            return when (config.style) {
                SignatureFrameStyle.CLEAN_WHITE,
                SignatureFrameStyle.MATTE_BLACK -> {
                    val sidePadding = (shortEdge * SignatureFrame.SIDE_PADDING_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_SIDE_PADDING_PX)
                    val bottomBarHeight = (shortEdge * SignatureFrame.BOTTOM_BAR_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_BOTTOM_BAR_PX)
                    val left = if (config.showDeviceName) {
                        sanitizeLabel(deviceMarketingName)
                    } else {
                        ""
                    }
                    val right = buildString {
                        if (presetUpper.isNotEmpty()) {
                            append(presetUpper)
                            append(Brand.FRAME_SEPARATOR)
                        }
                        append(Brand.FRAME_BRAND_MARK)
                    }
                    SignatureFrameLayout(
                        outputWidth = safeW + sidePadding * 2,
                        outputHeight = safeH + sidePadding + bottomBarHeight,
                        photoOffsetX = sidePadding,
                        photoOffsetY = sidePadding,
                        bottomBarHeight = bottomBarHeight,
                        leftText = left,
                        rightText = right
                    )
                }

                SignatureFrameStyle.POLAROID -> {
                    val sidePadding = (shortEdge * SignatureFrame.POLAROID_SIDE_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_SIDE_PADDING_PX * 2)
                    val topPadding = (shortEdge * SignatureFrame.POLAROID_TOP_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_SIDE_PADDING_PX * 2)
                    val bottomChin = (shortEdge * SignatureFrame.POLAROID_BOTTOM_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_POLAROID_BOTTOM_PX)
                    val caption = buildString {
                        if (presetUpper.isNotEmpty()) {
                            append(presetUpper)
                            append(Brand.FRAME_SEPARATOR)
                        }
                        append(Brand.FRAME_BRAND_MARK)
                    }
                    SignatureFrameLayout(
                        outputWidth = safeW + sidePadding * 2,
                        outputHeight = safeH + topPadding + bottomChin,
                        photoOffsetX = sidePadding,
                        photoOffsetY = topPadding,
                        bottomBarHeight = bottomChin,
                        leftText = "",
                        rightText = caption
                    )
                }

                SignatureFrameStyle.FILM_35MM -> {
                    val sidePadding = (shortEdge * SignatureFrame.FILM_SIDE_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_SIDE_PADDING_PX)
                    val railHeight = (shortEdge * SignatureFrame.FILM_RAIL_RATIO)
                        .roundToInt()
                        .coerceAtLeast(SignatureFrame.MIN_FILM_RAIL_PX)
                    val bottomMark = if (presetUpper.isNotEmpty()) {
                        "${SignatureFrame.FILM_FRAME_INDEX}${Brand.FRAME_SEPARATOR}$presetUpper"
                    } else {
                        SignatureFrame.FILM_FRAME_INDEX
                    }
                    SignatureFrameLayout(
                        outputWidth = safeW + sidePadding * 2,
                        outputHeight = safeH + railHeight * 2,
                        photoOffsetX = sidePadding,
                        photoOffsetY = railHeight,
                        bottomBarHeight = railHeight,
                        leftText = SignatureFrame.FILM_EDGE_STOCK,
                        rightText = bottomMark
                    )
                }
            }
        }
    }
}
