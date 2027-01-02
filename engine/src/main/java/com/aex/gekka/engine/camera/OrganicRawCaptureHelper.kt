package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import com.aex.gekka.domain.camera.OrganicRawPolicy
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.engine.shader.OrganicRawGpuProcessor
import com.aex.gekka.engine.shader.RawFrameBuffer
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class CapturedRawFrame(
    val buffer: RawFrameBuffer,
    val result: TotalCaptureResult,
    val dngBytes: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CapturedRawFrame

        if (buffer != other.buffer) return false
        if (result != other.result) return false
        if (!dngBytes.contentEquals(other.dngBytes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result1 = buffer.hashCode()
        result1 = 31 * result1 + result.hashCode()
        result1 = 31 * result1 + (dngBytes?.contentHashCode() ?: 0)
        return result1
    }
}

internal object OrganicRawCaptureHelper {

    fun copyRawImageToBuffer(image: Image): RawFrameBuffer {
        val width = image.width
        val height = image.height
        val plane = image.planes[0]
        val src = plane.buffer
        src.rewind()
        val rowStride = plane.rowStride
        val packedRowBytes = width * 2
        val out = ByteBuffer.allocateDirect(height * packedRowBytes).order(ByteOrder.LITTLE_ENDIAN)
        if (rowStride == packedRowBytes) {
            out.put(src)
        } else {
            val rowBuf = ByteArray(packedRowBytes)
            for (y in 0 until height) {
                src.position(y * rowStride)
                src.get(rowBuf, 0, packedRowBytes)
                out.put(rowBuf)
            }
        }
        out.rewind()
        return RawFrameBuffer(width = width, height = height, buffer = out)
    }

    fun encodeDngBytes(
        chars: CameraCharacteristics,
        result: TotalCaptureResult,
        image: Image,
        jpegOrientationDegrees: Int
    ): ByteArray? = runCatching {
        ByteArrayOutputStream().use { baos ->
            DngCreator(chars, result).use { dng ->
                dng.setOrientation(degreesToExifOrientation(jpegOrientationDegrees))
                dng.writeImage(baos, image)
            }
            baos.toByteArray()
        }
    }.onFailure { err ->
        Timber.w(err, "Failed to encode DNG sidecar")
    }.getOrNull()

    fun developOrganicFrames(
        cameraManager: CameraManager,
        logicalChars: CameraCharacteristics?,
        frames: List<CapturedRawFrame>,
        activeLens: LensType,
        currentZoomRatio: Float,
        jpegOrientationDegrees: Int,
        gpuProcessor: OrganicRawGpuProcessor
    ): OrganicCaptureResult? {
        if (frames.isEmpty()) return null
        val ref = frames.first()
        val physChars = RawSensorMetadataExtractor.resolveActivePhysicalCharacteristics(
            cameraManager = cameraManager,
            logicalChars = logicalChars,
            result = ref.result
        )
        val digitalCrop = OrganicRawPolicy.effectiveDigitalZoom(activeLens, currentZoomRatio)
        val metadata = RawSensorMetadataExtractor.extract(
            chars = physChars,
            result = ref.result,
            digitalZoomCropFactor = digitalCrop,
            jpegOrientationDegrees = jpegOrientationDegrees
        )
        val jpegBytes = try {
            gpuProcessor.developToJpegBytes(
                frames = frames.map { it.buffer },
                metadata = metadata
            )
        } catch (oom: OutOfMemoryError) {
            Timber.e(oom, "Out of memory developing RAW_SENSOR burst on GPU")
            return null
        } catch (err: IllegalStateException) {
            Timber.e(err, "GPU state failure developing RAW_SENSOR burst")
            return null
        } catch (err: IllegalArgumentException) {
            Timber.e(err, "Invalid metadata/frame developing RAW_SENSOR burst")
            return null
        }
        return OrganicCaptureResult(
            jpegBytes = jpegBytes,
            dngBytes = ref.dngBytes
        )
    }

    internal fun degreesToExifOrientation(degrees: Int): Int = when (((degrees % 360) + 360) % 360) {
        90 -> 6  // ExifInterface.ORIENTATION_ROTATE_90
        180 -> 3 // ExifInterface.ORIENTATION_ROTATE_180
        270 -> 8 // ExifInterface.ORIENTATION_ROTATE_270
        else -> 1 // ExifInterface.ORIENTATION_NORMAL
    }
}
