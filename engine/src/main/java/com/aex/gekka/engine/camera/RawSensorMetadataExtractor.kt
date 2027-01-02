package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.BlackLevelPattern
import android.hardware.camera2.params.ColorSpaceTransform

/**
 * Extracted per-shot Camera2 RAW metadata needed by [com.aex.gekka.engine.shader.OrganicRawGpuProcessor].
 */
internal data class RawSensorMetadata(
    val cfaPattern: Int,
    val blackLevel: FloatArray,
    val whiteLevel: Float,
    val wbGains: FloatArray,
    val colorMatrixSrgb: FloatArray,
    val lensShadingMap: FloatArray?,
    val lensShadingCols: Int,
    val lensShadingRows: Int,
    val digitalZoomCropFactor: Float,
    val jpegOrientationDegrees: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as RawSensorMetadata

        if (cfaPattern != other.cfaPattern) return false
        if (whiteLevel != other.whiteLevel) return false
        if (lensShadingCols != other.lensShadingCols) return false
        if (lensShadingRows != other.lensShadingRows) return false
        if (digitalZoomCropFactor != other.digitalZoomCropFactor) return false
        if (jpegOrientationDegrees != other.jpegOrientationDegrees) return false
        if (!blackLevel.contentEquals(other.blackLevel)) return false
        if (!wbGains.contentEquals(other.wbGains)) return false
        if (!colorMatrixSrgb.contentEquals(other.colorMatrixSrgb)) return false
        if (!lensShadingMap.contentEquals(other.lensShadingMap)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = cfaPattern
        result = 31 * result + whiteLevel.hashCode()
        result = 31 * result + lensShadingCols
        result = 31 * result + lensShadingRows
        result = 31 * result + digitalZoomCropFactor.hashCode()
        result = 31 * result + jpegOrientationDegrees
        result = 31 * result + blackLevel.contentHashCode()
        result = 31 * result + wbGains.contentHashCode()
        result = 31 * result + colorMatrixSrgb.contentHashCode()
        result = 31 * result + (lensShadingMap?.contentHashCode() ?: 0)
        return result
    }
}

internal object RawSensorMetadataExtractor {

    // D50 XYZ -> Linear sRGB (D65) with Bradford chromatic adaptation
    private val XYZ_D50_TO_LINEAR_SRGB = floatArrayOf(
        3.133856f, -1.616867f, -0.490615f,
        -0.978768f, 1.916142f, 0.033454f,
        0.071945f, -0.228991f, 1.405243f
    )

    fun resolveActivePhysicalCharacteristics(
        cameraManager: CameraManager,
        logicalChars: CameraCharacteristics?,
        result: TotalCaptureResult
    ): CameraCharacteristics? {
        val activePhysId = runCatching {
            result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
        }.getOrNull()
        if (!activePhysId.isNullOrBlank()) {
            val physChars = runCatching { cameraManager.getCameraCharacteristics(activePhysId) }.getOrNull()
            if (physChars != null) return physChars
        }
        return logicalChars
    }

    fun extract(
        chars: CameraCharacteristics?,
        result: TotalCaptureResult,
        digitalZoomCropFactor: Float,
        jpegOrientationDegrees: Int
    ): RawSensorMetadata {
        val cfa = (chars?.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
            ?: CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_RGGB)
            .coerceIn(0, 3)

        val dynamicBlack = result.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
        val staticBlack: BlackLevelPattern? = chars?.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)
        val blackLevel = FloatArray(4) { idx ->
            when {
                dynamicBlack != null && idx < dynamicBlack.size -> dynamicBlack[idx]
                staticBlack != null -> staticBlack.getOffsetForIndex(idx % 2, idx / 2).toFloat()
                else -> 64f
            }
        }

        val whiteLevel = (result.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL)
            ?: chars?.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL)
            ?: 1023).toFloat().coerceAtLeast(255f)

        val neutral = result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)
        val wbGains = if (neutral != null && neutral.size >= 3) {
            normalizeWbGains(
                neutral[0].toFloat(),
                neutral[1].toFloat(),
                neutral[2].toFloat()
            )
        } else {
            floatArrayOf(1.8f, 1.0f, 1.5f)
        }

        val colorTransform1 = chars?.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1)
        val forwardTransform1 = chars?.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX1)
        val colorMatrixSrgb = computeCameraToLinearSrgbMatrix(
            forwardMatrix = transformToFloatArray(forwardTransform1),
            colorTransform = transformToFloatArray(colorTransform1)
        )

        val lscObj = result.get(CaptureResult.STATISTICS_LENS_SHADING_CORRECTION_MAP)
        val lscCols = lscObj?.columnCount ?: 0
        val lscRows = lscObj?.rowCount ?: 0
        val lscFloats = if (lscObj != null && lscCols > 0 && lscRows > 0) {
            FloatArray(lscCols * lscRows * 4).also { lscObj.copyGainFactors(it, 0) }
        } else {
            null
        }

        return RawSensorMetadata(
            cfaPattern = cfa,
            blackLevel = blackLevel,
            whiteLevel = whiteLevel,
            wbGains = wbGains,
            colorMatrixSrgb = colorMatrixSrgb,
            lensShadingMap = lscFloats,
            lensShadingCols = lscCols,
            lensShadingRows = lscRows,
            digitalZoomCropFactor = digitalZoomCropFactor.coerceIn(1.0f, 2.0f),
            jpegOrientationDegrees = ((jpegOrientationDegrees % 360) + 360) % 360
        )
    }

    internal fun normalizeWbGains(rNeutral: Float, gNeutral: Float, bNeutral: Float): FloatArray {
        val rInv = if (rNeutral > 1e-4f) 1f / rNeutral else 1f
        val gInv = if (gNeutral > 1e-4f) 1f / gNeutral else 1f
        val bInv = if (bNeutral > 1e-4f) 1f / bNeutral else 1f
        val norm = gInv.coerceAtLeast(1e-4f)
        return floatArrayOf(
            (rInv / norm).coerceIn(0.5f, 6.0f),
            1.0f,
            (bInv / norm).coerceIn(0.5f, 6.0f)
        )
    }

    internal fun computeCameraToLinearSrgbMatrix(
        forwardMatrix: FloatArray?,
        colorTransform: FloatArray?
    ): FloatArray {
        val camToXyz = when {
            forwardMatrix != null && forwardMatrix.size == 9 -> forwardMatrix
            colorTransform != null && colorTransform.size == 9 -> invert3x3(colorTransform)
            else -> null
        } ?: return floatArrayOf(
            1.45f, -0.35f, -0.10f,
            -0.25f, 1.35f, -0.10f,
            0.02f, -0.45f, 1.43f
        )
        return multiply3x3(XYZ_D50_TO_LINEAR_SRGB, camToXyz)
    }

    private fun transformToFloatArray(transform: ColorSpaceTransform?): FloatArray? {
        if (transform == null) return null
        return FloatArray(9) { idx ->
            val row = idx / 3
            val col = idx % 3
            transform.getElement(col, row).toFloat()
        }
    }

    internal fun multiply3x3(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(9)
        for (r in 0..2) {
            for (c in 0..2) {
                out[r * 3 + c] =
                    a[r * 3] * b[c] +
                    a[r * 3 + 1] * b[3 + c] +
                    a[r * 3 + 2] * b[6 + c]
            }
        }
        return out
    }

    internal fun invert3x3(m: FloatArray): FloatArray? {
        val a00 = m[0]; val a01 = m[1]; val a02 = m[2]
        val a10 = m[3]; val a11 = m[4]; val a12 = m[5]
        val a20 = m[6]; val a21 = m[7]; val a22 = m[8]
        val c00 = a11 * a22 - a12 * a21
        val c01 = -(a10 * a22 - a12 * a20)
        val c02 = a10 * a21 - a11 * a20
        val det = a00 * c00 + a01 * c01 + a02 * c02
        if (!det.isFinite() || kotlin.math.abs(det) < 1e-6f) return null
        val invDet = 1f / det
        return floatArrayOf(
            c00 * invDet, (a02 * a21 - a01 * a22) * invDet, (a01 * a12 - a02 * a11) * invDet,
            c01 * invDet, (a00 * a22 - a02 * a20) * invDet, (a02 * a10 - a00 * a12) * invDet,
            c02 * invDet, (a01 * a20 - a00 * a21) * invDet, (a00 * a11 - a01 * a10) * invDet
        )
    }
}
