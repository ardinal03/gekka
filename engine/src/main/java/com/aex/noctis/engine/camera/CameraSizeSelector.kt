package com.aex.noctis.engine.camera

import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.util.Size
import kotlin.math.abs

/**
 * Selects optimal preview & still JPEG capture resolutions from Camera2 stream maps.
 */
internal object CameraSizeSelector {

    private const val MAX_PREVIEW_EDGE = 2560
    private const val MAX_STILL_EDGE = 4096

    fun choosePreviewSize(
        chars: CameraCharacteristics?,
        targetWidth: Int,
        targetHeight: Int
    ): Size {
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val choices = map?.getOutputSizes(SurfaceTexture::class.java)
            ?.takeIf { it.isNotEmpty() } ?: return Size(1920, 1440)
        val targetRatio = maxOf(targetWidth, targetHeight).toFloat() / minOf(targetWidth, targetHeight).toFloat()
        return choices
            .filter { it.width <= MAX_PREVIEW_EDGE && it.height <= MAX_PREVIEW_EDGE }
            .minByOrNull { size ->
                val ratio = maxOf(size.width, size.height).toFloat() / minOf(size.width, size.height).toFloat()
                abs(ratio - targetRatio) * 1000f + abs(size.width - maxOf(targetWidth, targetHeight)) * 0.05f
            } ?: choices.firstOrNull() ?: Size(1920, 1440)
    }

    fun chooseStillCaptureSize(chars: CameraCharacteristics?): Size {
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val choices = map?.getOutputSizes(ImageFormat.JPEG) ?: return Size(4000, 3000)
        return choices
            .filter { maxOf(it.width, it.height) <= MAX_STILL_EDGE }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: choices.minByOrNull { abs(maxOf(it.width, it.height) - 4000) }
            ?: Size(4000, 3000)
    }
}
