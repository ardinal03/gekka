package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.media.ImageReader
import android.os.Handler
import android.view.Surface
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.engine.shader.OrganicRawGpuProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializes still JPEG and RAW Organik burst captures under a single [captureMutex].
 */
internal class CameraCaptureCoordinator(
    cameraManager: CameraManager,
    defaultDispatcher: CoroutineDispatcher,
    private val host: CaptureHost
) {

    internal class PendingJpegCapture(
        val id: Long,
        val deferred: CompletableDeferred<ByteArray?>,
        @Volatile var expectedTimestampNs: Long? = null
    )

    internal interface CaptureHost {
        val cameraDevice: CameraDevice?
        val captureSession: CameraCaptureSession?
        val extensionSession: CameraExtensionSession?
        val imageReader: ImageReader?
        val rawImageReader: ImageReader?
        val previewSurface: Surface?
        val activeCharacteristics: CameraCharacteristics?
        val activeHasFlashUnit: Boolean
        val activeLens: LensType
        val activeExtension: ExtensionMode
        val flashMode: FlashMode
        val proOverrides: ProOverrides
        val isSurfaceAttached: Boolean
        val cameraHandler: Handler?
        val cameraExecutor: Executor?
        val isAeAfLocked: Boolean
        var isAeLockSuspendedForEvDrag: Boolean
        fun currentRequestConfig(): RequestConfigSnapshot
        fun postIfAlive(block: () -> Unit): Boolean
        fun updateRepeatingRequestLocked()
    }

    private val captureMutex = Mutex()
    private val aePrecaptureTracker = AePrecaptureTracker()
    private val organicGpuProcessor = OrganicRawGpuProcessor()
    private val nextCaptureId = AtomicLong(0L)

    @Volatile
    private var pendingCapture: PendingJpegCapture? = null

    @Volatile
    private var pendingAePrecapture: CompletableDeferred<Unit>? = null

    @Volatile
    private var pendingRawBurst: CompletableDeferred<List<CapturedRawFrame>?>? = null

    private val jpegRunner = StillJpegCaptureRunner(
        host = host,
        aePrecaptureTracker = aePrecaptureTracker,
        nextCaptureId = { nextCaptureId.incrementAndGet() },
        onPendingJpegChanged = { pending -> pendingCapture = pending },
        clearPendingJpegIfSame = { pending ->
            if (pendingCapture?.id == pending.id) {
                pendingCapture = null
            }
        },
        onPendingAePrecaptureChanged = { precapture -> pendingAePrecapture = precapture },
        getPendingAePrecapture = { pendingAePrecapture },
        processAePrecaptureResult = { res, isTotal -> processAePrecaptureResult(res, isTotal) }
    )

    private val organicRawRunner = OrganicRawBurstRunner(
        cameraManager = cameraManager,
        defaultDispatcher = defaultDispatcher,
        host = host,
        organicGpuProcessor = organicGpuProcessor,
        onActiveBurstChanged = { deferred -> pendingRawBurst = deferred }
    )

    fun completePendingJpeg(bytes: ByteArray?, imageTimestampNs: Long? = null) {
        val current = pendingCapture ?: return
        val expectedTs = current.expectedTimestampNs
        if (bytes != null && imageTimestampNs != null && expectedTs != null && imageTimestampNs != expectedTs) {
            return
        }
        current.deferred.complete(bytes)
    }

    fun resetOnRelease() {
        cancelPendingCaptures()
        aePrecaptureTracker.reset()
    }

    fun cancelPendingCaptures() {
        pendingAePrecapture?.complete(Unit)
        pendingAePrecapture = null
        pendingCapture?.deferred?.complete(null)
        pendingCapture = null
        pendingRawBurst?.complete(null)
        pendingRawBurst = null
    }

    fun processAePrecaptureResult(result: CaptureResult, isTotalResult: Boolean) {
        val precapture = pendingAePrecapture ?: return
        val ready = aePrecaptureTracker.onResult(
            frameNumber = result.frameNumber,
            aeState = result.get(CaptureResult.CONTROL_AE_STATE),
            flashMode = host.flashMode,
            isTotalResult = isTotalResult
        )
        if (ready) {
            precapture.complete(Unit)
        }
    }

    suspend fun captureJpegBytes(): ByteArray? = captureMutex.withLock {
        jpegRunner.capture()
    }

    suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? = captureMutex.withLock {
        organicRawRunner.capture(
            frameCount = frameCount,
            includeDng = includeDng,
            onBurstProgress = onBurstProgress
        )
    }
}
