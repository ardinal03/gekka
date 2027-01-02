package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/**
 * Serializes still JPEG and RAW Organik burst captures, including AE precapture flash convergence.
 */
internal class CameraCaptureCoordinator(
    private val cameraManager: CameraManager,
    private val defaultDispatcher: CoroutineDispatcher,
    private val host: CaptureHost
) {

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

    @Volatile
    private var pendingCapture: CompletableDeferred<ByteArray?>? = null

    @Volatile
    private var pendingAePrecapture: CompletableDeferred<Unit>? = null

    fun completePendingJpeg(bytes: ByteArray?) {
        pendingCapture?.complete(bytes)
    }

    fun resetOnRelease() {
        cancelPendingCaptures()
        aePrecaptureTracker.reset()
    }

    fun cancelPendingCaptures() {
        pendingAePrecapture?.complete(Unit)
        pendingAePrecapture = null
        pendingCapture?.complete(null)
        pendingCapture = null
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
        val ranPrecapture = runAePrecaptureIfNeeded()
        val deferred = CompletableDeferred<ByteArray?>()
        pendingCapture = deferred

        val posted = host.postIfAlive {
            val device = host.cameraDevice
            val reader = host.imageReader
            val readerSurface = reader?.surface
            val localHandler = host.cameraHandler
            val localExecutor = host.cameraExecutor
            if (device == null || readerSurface == null || !host.isSurfaceAttached || localHandler == null || localExecutor == null) {
                deferred.complete(null)
                return@postIfAlive
            }

            try {
                while (true) {
                    val stale = reader.acquireNextImage() ?: break
                    stale.close()
                }
            } catch (e: Exception) {
                Timber.d(e, "Best-effort stale frame drain")
            }

            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(readerSurface)
                    CaptureRequestConfigurator.applyStillCaptureParams(this, host.currentRequestConfig())
                }
                val extSession = host.extensionSession
                val stdSession = host.captureSession
                when {
                    extSession != null -> extSession.capture(
                        builder.build(),
                        localExecutor,
                        object : CameraExtensionSession.ExtensionCaptureCallback() {
                            override fun onCaptureFailed(session: CameraExtensionSession, request: CaptureRequest) {
                                deferred.complete(null)
                            }

                            override fun onCaptureSequenceAborted(session: CameraExtensionSession, sequenceId: Int) {
                                deferred.complete(null)
                            }
                        }
                    )
                    stdSession != null -> stdSession.capture(
                        builder.build(),
                        object : CameraCaptureSession.CaptureCallback() {
                            override fun onCaptureFailed(
                                session: CameraCaptureSession,
                                request: CaptureRequest,
                                failure: CaptureFailure
                            ) {
                                deferred.complete(null)
                            }

                            override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                                deferred.complete(null)
                            }
                        },
                        localHandler
                    )
                    else -> deferred.complete(null)
                }
            }.onFailure { deferred.complete(null) }
        }
        if (!posted) {
            deferred.complete(null)
        }

        val timeoutMs = if (host.activeExtension == ExtensionMode.NIGHT) {
            NIGHT_CAPTURE_TIMEOUT_MS
        } else {
            CAPTURE_TIMEOUT_MS
        }
        try {
            withTimeoutOrNull(timeoutMs.milliseconds) { deferred.await() }
        } finally {
            if (pendingCapture === deferred) pendingCapture = null
            if (ranPrecapture) {
                host.postIfAlive {
                    if (host.isAeAfLocked && host.isAeLockSuspendedForEvDrag) {
                        host.isAeLockSuspendedForEvDrag = false
                    }
                    cancelAePrecaptureLocked()
                }
            }
        }
    }

    suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? = captureMutex.withLock {
        val count = frameCount.coerceIn(1, MAX_ORGANIC_RAW_FRAMES)
        val rawDeferred = CompletableDeferred<List<CapturedRawFrame>?>()
        val config = host.currentRequestConfig()
        val activeZoom = config.zoomRatio
        val activeLensSnapshot = host.activeLens
        val jpegOrientation = config.jpegOrientationDegrees

        val posted = host.postIfAlive {
            val device = host.cameraDevice
            val rawReader = host.rawImageReader
            val rawSurface = rawReader?.surface
            val stdSession = host.captureSession
            val localHandler = host.cameraHandler
            if (device == null || rawReader == null || rawSurface == null || stdSession == null || !host.isSurfaceAttached || localHandler == null) {
                rawDeferred.complete(null)
                return@postIfAlive
            }

            try {
                while (true) {
                    val stale = rawReader.acquireNextImage() ?: break
                    stale.close()
                }
            } catch (e: Exception) {
                Timber.d(e, "Best-effort stale RAW drain")
            }

            val pendingImages = mutableListOf<Image>()
            val pendingResults = mutableListOf<TotalCaptureResult>()
            val collectedFrames = mutableListOf<CapturedRawFrame>()
            var dngCaptured = false

            fun tryFinishOrPair() {
                while (pendingImages.isNotEmpty() && pendingResults.isNotEmpty() && collectedFrames.size < count) {
                    val img = pendingImages.removeAt(0)
                    val res = pendingResults.removeAt(0)
                    try {
                        val dngBytes = if (includeDng && !dngCaptured && collectedFrames.isEmpty()) {
                            dngCaptured = true
                            val physChars = RawSensorMetadataExtractor.resolveActivePhysicalCharacteristics(
                                cameraManager, host.activeCharacteristics, res
                            )
                            if (physChars != null) {
                                OrganicRawCaptureHelper.encodeDngBytes(physChars, res, img, jpegOrientation)
                            } else {
                                null
                            }
                        } else {
                            null
                        }
                        val buffer = OrganicRawCaptureHelper.copyRawImageToBuffer(img)
                        collectedFrames.add(CapturedRawFrame(buffer = buffer, result = res, dngBytes = dngBytes))
                        onBurstProgress(collectedFrames.size.toFloat() / count.toFloat())
                    } finally {
                        img.close()
                    }
                }
                if (collectedFrames.size >= count && !rawDeferred.isCompleted) {
                    rawReader.setOnImageAvailableListener(null, null)
                    rawDeferred.complete(collectedFrames.toList())
                }
            }

            rawReader.setOnImageAvailableListener({ reader ->
                val img = reader.acquireNextImage() ?: return@setOnImageAvailableListener
                if (rawDeferred.isCompleted) {
                    img.close()
                    return@setOnImageAvailableListener
                }
                pendingImages.add(img)
                tryFinishOrPair()
            }, localHandler)

            val callback = object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    if (rawDeferred.isCompleted) return
                    pendingResults.add(result)
                    tryFinishOrPair()
                }

                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: CaptureFailure
                ) {
                    if (!rawDeferred.isCompleted) {
                        rawReader.setOnImageAvailableListener(null, null)
                        pendingImages.forEach { safeClose { it.close() } }
                        pendingImages.clear()
                        rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                    }
                }

                override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                    if (!rawDeferred.isCompleted) {
                        rawReader.setOnImageAvailableListener(null, null)
                        pendingImages.forEach { safeClose { it.close() } }
                        pendingImages.clear()
                        rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                    }
                }
            }

            runCatching {
                val requests = List(count) {
                    device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                        addTarget(rawSurface)
                        CaptureRequestConfigurator.applyStillCaptureParams(this, config)
                        set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON)
                    }.build()
                }
                if (requests.size == 1) {
                    stdSession.capture(requests[0], callback, localHandler)
                } else {
                    stdSession.captureBurst(requests, callback, localHandler)
                }
            }.onFailure {
                rawReader.setOnImageAvailableListener(null, null)
                pendingImages.forEach { safeClose { it.close() } }
                pendingImages.clear()
                if (!rawDeferred.isCompleted) rawDeferred.complete(null)
            }
        }
        if (!posted) {
            rawDeferred.complete(null)
        }

        val frames = withTimeoutOrNull(CAPTURE_TIMEOUT_MS.milliseconds) { rawDeferred.await() }
        if (frames.isNullOrEmpty()) return@withLock null
        withContext(defaultDispatcher) {
            OrganicRawCaptureHelper.developOrganicFrames(
                cameraManager = cameraManager,
                logicalChars = host.activeCharacteristics,
                frames = frames,
                activeLens = activeLensSnapshot,
                currentZoomRatio = activeZoom,
                jpegOrientationDegrees = jpegOrientation,
                gpuProcessor = organicGpuProcessor
            )
        }
    }

    private suspend fun runAePrecaptureIfNeeded(): Boolean {
        val precapture = CompletableDeferred<Unit>()
        val triggered = AtomicBoolean(false)
        val posted = host.postIfAlive {
            val device = host.cameraDevice
            val prevSurface = host.previewSurface
            val stdSession = host.captureSession
            val localHandler = host.cameraHandler
            val overrides = host.proOverrides
            val manualExposure = overrides.enabled &&
                (overrides.iso != null || overrides.shutterTimeNanos != null)
            val needsPrecapture = stdSession != null &&
                host.extensionSession == null &&
                device != null &&
                prevSurface != null &&
                localHandler != null &&
                host.isSurfaceAttached &&
                host.activeHasFlashUnit &&
                !manualExposure &&
                (host.flashMode == FlashMode.ON || host.flashMode == FlashMode.AUTO)

            if (!needsPrecapture) {
                precapture.complete(Unit)
                return@postIfAlive
            }

            triggered.set(true)
            aePrecaptureTracker.reset()
            pendingAePrecapture = precapture
            if (host.isAeAfLocked && !host.isAeLockSuspendedForEvDrag) {
                host.isAeLockSuspendedForEvDrag = true
                host.updateRepeatingRequestLocked()
            }
            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(prevSurface)
                    CaptureRequestConfigurator.applyPreviewParams(
                        this,
                        host.currentRequestConfig().copy(aeLockEnabled = false)
                    )
                    set(
                        CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                        CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START
                    )
                }
                stdSession.capture(
                    builder.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureStarted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            timestamp: Long,
                            frameNumber: Long
                        ) {
                            if (pendingAePrecapture === precapture) {
                                aePrecaptureTracker.onTriggerStarted(frameNumber)
                            }
                        }

                        override fun onCaptureProgressed(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            partialResult: CaptureResult
                        ) {
                            processAePrecaptureResult(partialResult, isTotalResult = false)
                        }

                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            processAePrecaptureResult(result, isTotalResult = true)
                        }

                        override fun onCaptureFailed(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            failure: CaptureFailure
                        ) {
                            if (pendingAePrecapture === precapture) {
                                pendingAePrecapture = null
                            }
                            precapture.complete(Unit)
                        }

                        override fun onCaptureSequenceAborted(
                            session: CameraCaptureSession,
                            sequenceId: Int
                        ) {
                            if (pendingAePrecapture === precapture) {
                                pendingAePrecapture = null
                            }
                            precapture.complete(Unit)
                        }
                    },
                    localHandler
                )
            }.onFailure {
                pendingAePrecapture = null
                precapture.complete(Unit)
            }
        }
        if (!posted) return false
        try {
            withTimeoutOrNull(AE_PRECAPTURE_TIMEOUT_MS.milliseconds) { precapture.await() }
        } finally {
            if (pendingAePrecapture === precapture) {
                pendingAePrecapture = null
            }
            host.postIfAlive {
                aePrecaptureTracker.reset()
            }
        }
        return triggered.get()
    }

    private fun cancelAePrecaptureLocked() {
        val device = host.cameraDevice ?: return
        val prevSurface = host.previewSurface ?: return
        val stdSession = host.captureSession ?: return
        val localHandler = host.cameraHandler ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, host.currentRequestConfig())
                set(
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL
                )
            }
            stdSession.capture(builder.build(), null, localHandler)
        } catch (e: Exception) {
            Timber.d(e, "Best-effort AE precapture reset")
        }
    }

    private inline fun safeClose(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        }
    }

    private companion object {
        const val CAPTURE_TIMEOUT_MS = 8_000L
        const val NIGHT_CAPTURE_TIMEOUT_MS = 15_000L
        const val AE_PRECAPTURE_TIMEOUT_MS = 2_500L
        const val MAX_ORGANIC_RAW_FRAMES = 5
    }
}
