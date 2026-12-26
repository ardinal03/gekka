package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.NoctisConstants.Brand
import com.aex.noctis.domain.model.NoctisConstants.SignatureFrame
import com.aex.noctis.domain.model.SignatureFrameConfig
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure layout calculator for Noctis's opt-in Leica/Hasselblad Signature Frame.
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
        fun compute(
            photoWidth: Int,
            photoHeight: Int,
            config: SignatureFrameConfig,
            deviceMarketingName: String,
            presetName: String
        ): SignatureFrameLayout {
            val safeW = photoWidth.coerceAtLeast(1)
            val safeH = photoHeight.coerceAtLeast(1)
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
            val sidePadding = (shortEdge * SignatureFrame.SIDE_PADDING_RATIO)
                .roundToInt()
                .coerceAtLeast(SignatureFrame.MIN_SIDE_PADDING_PX)
            val topPadding = sidePadding
            val bottomBarHeight = (shortEdge * SignatureFrame.BOTTOM_BAR_RATIO)
                .roundToInt()
                .coerceAtLeast(SignatureFrame.MIN_BOTTOM_BAR_PX)

            val left = if (config.showDeviceName) {
                deviceMarketingName.trim().uppercase(Locale.US)
            } else {
                ""
            }
            val right = buildString {
                if (config.showPresetName && presetName.isNotBlank()) {
                    append(presetName.trim().uppercase(Locale.US))
                    append(Brand.FRAME_SEPARATOR)
                }
                append(Brand.FRAME_BRAND_MARK)
            }

            return SignatureFrameLayout(
                outputWidth = safeW + sidePadding * 2,
                outputHeight = safeH + topPadding + bottomBarHeight,
                photoOffsetX = sidePadding,
                photoOffsetY = topPadding,
                bottomBarHeight = bottomBarHeight,
                leftText = left,
                rightText = right
            )
        }
    }
}
