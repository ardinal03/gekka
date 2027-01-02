package com.aex.gekka.engine.camera

import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.util.Size
import kotlin.math.abs

/**
 * Selects optimal preview & still JPEG capture resolutions from Camera2 stream maps
 * (or Extension-supported size lists) with a quality resolution floor so wide 19.5:9
 * screens never pick blurry sub-720p preview buffers.
 */
internal object CameraSizeSelector {

    private const val MAX_PREVIEW_EDGE = 2560
    private const val MIN_PREFERRED_PREVIEW_SHORT_EDGE = 1080
    private const val MIN_FALLBACK_PREVIEW_SHORT_EDGE = 720
    private const val MAX_STILL_EDGE = 4096
    private const val NATIVE_SENSOR_ASPECT_4_3 = 4f / 3f

    fun choosePreviewSize(
        chars: CameraCharacteristics?,
        targetWidth: Int,
        targetHeight: Int,
        overrideChoices: List<Size>? = null
    ): Size {
        val rawChoices = overrideChoices?.takeIf { it.isNotEmpty() }
            ?: chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(SurfaceTexture::class.java)
                ?.toList()
                ?.takeIf { it.isNotEmpty() }
            ?: return Size(1920, 1440)

        val [w, h] = choosePreviewDimensions(
            rawChoices = rawChoices.map { it.width to it.height },
            targetWidth = targetWidth,
            targetHeight = targetHeight
        )
        return Size(w, h)
    }

    internal fun choosePreviewDimensions(
        rawChoices: List<Pair<Int, Int>>,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<Int, Int> {
        if (rawChoices.isEmpty()) return 1920 to 1440

        val bounded = rawChoices.filter { [w, h] -> w <= MAX_PREVIEW_EDGE && h <= MAX_PREVIEW_EDGE }
        val qualityPool = bounded.filter { [w, h] -> minOf(w, h) >= MIN_PREFERRED_PREVIEW_SHORT_EDGE }
            .ifEmpty { bounded.filter { [w, h] -> minOf(w, h) >= MIN_FALLBACK_PREVIEW_SHORT_EDGE } }
            .ifEmpty { bounded }
            .ifEmpty { rawChoices }

        // Always target native 4:3 sensor aspect so Standard, Night/Bokeh/HDR Extensions, and Front
        // cameras share identical FOV & aspect ratio (eliminates aspect jumps on preset/mode switches
        // and keeps 3:4 photo framing 100% WYSIWYG with the 4:3 still capture sensor).
        val preferredLongEdge = maxOf(targetWidth, targetHeight).coerceIn(1440, 1920)
        return qualityPool.minByOrNull { [w, h] ->
            val longEdge = maxOf(w, h)
            val shortEdge = minOf(w, h).coerceAtLeast(1)
            val ratio = longEdge.toFloat() / shortEdge.toFloat()
            abs(ratio - NATIVE_SENSOR_ASPECT_4_3) * 2000f + abs(longEdge - preferredLongEdge) * 0.05f
        } ?: rawChoices.firstOrNull() ?: (1920 to 1440)
    }

    fun chooseStillCaptureSize(
        chars: CameraCharacteristics?,
        overrideChoices: List<Size>? = null
    ): Size {
        val choices = overrideChoices?.takeIf { it.isNotEmpty() }
            ?: chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.JPEG)
                ?.toList()
                ?.takeIf { it.isNotEmpty() }
            ?: return Size(4000, 3000)

        val [w, h] = chooseStillDimensions(choices.map { it.width to it.height })
        return Size(w, h)
    }

    internal fun chooseStillDimensions(choices: List<Pair<Int, Int>>): Pair<Int, Int> {
        if (choices.isEmpty()) return 4000 to 3000
        return choices
            .filter { [w, h] -> maxOf(w, h) <= MAX_STILL_EDGE }
            .maxByOrNull { [w, h] -> w.toLong() * h.toLong() }
            ?: choices.minByOrNull { [w, h] -> abs(maxOf(w, h) - 4000) }
            ?: (4000 to 3000)
    }

    fun chooseRawCaptureSize(chars: CameraCharacteristics?): Size? {
        val choices = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.RAW_SENSOR)
            ?.toList()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        return choices
            .filter { maxOf(it.width, it.height) <= MAX_STILL_EDGE }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: choices.maxByOrNull { it.width.toLong() * it.height.toLong() }
    }
}
