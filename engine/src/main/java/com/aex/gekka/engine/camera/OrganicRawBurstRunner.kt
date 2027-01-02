package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.engine.shader.OrganicRawGpuProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.milliseconds

/**
 * Executes multi-frame `RAW_SENSOR` burst captures and hands frames off to [OrganicRawCaptureHelper].
 */
internal class OrganicRawBurstRunner(
    private val cameraManager: CameraManager,
    private val defaultDispatcher: CoroutineDispatcher,
    private val host: CameraCaptureCoordinator.CaptureHost,
    private val organicGpuProcessor: OrganicRawGpuProcessor,
    private val onActiveBurstChanged: (CompletableDeferred<List<CapturedRawFrame>?>?) -> Unit = {}
) {

    private data class BurstCaptureContext(
        val activeLens: LensType,
        val zoomRatio: Float,
        val jpegOrientationDegrees: Int,
        val characteristics: CameraCharacteristics?
    )

    suspend fun capture(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? {
        val count = frameCount.coerceIn(1, MAX_ORGANIC_RAW_FRAMES)
        val rawDeferred = CompletableDeferred<List<CapturedRawFrame>?>()
        onActiveBurstChanged(rawDeferred)
        val finished = AtomicBoolean(false)
        val captureCtxRef = AtomicReference<BurstCaptureContext?>()

        val pendingLock = Any()
        // Guarded by pendingLock
        val pendingImages = mutableListOf<Image>()
        val pendingResults = mutableListOf<TotalCaptureResult>()
        val attachedReaderRef = AtomicReference<ImageReader?>(null)

        fun drainPendingLocked() {
            pendingImages.forEach { safeClose { it.close() } }
            pendingImages.clear()
            pendingResults.clear()
        }

        val posted = host.postIfAlive {
            if (finished.get()) {
                rawDeferred.complete(null)
                return@postIfAlive
            }
            val device = host.cameraDevice
            val rawReader = host.rawImageReader
            val rawSurface = rawReader?.surface
            val stdSession = host.captureSession
            val localHandler = host.cameraHandler
            if (device == null || rawReader == null || rawSurface == null || stdSession == null || !host.isSurfaceAttached || localHandler == null) {
                rawDeferred.complete(null)
                return@postIfAlive
            }
            attachedReaderRef.set(rawReader)

            val config = host.currentRequestConfig()
            val jpegOrientation = config.jpegOrientationDegrees
            captureCtxRef.set(
                BurstCaptureContext(
                    activeLens = host.activeLens,
                    zoomRatio = config.zoomRatio,
                    jpegOrientationDegrees = jpegOrientation,
                    characteristics = host.activeCharacteristics
                )
            )

            try {
                while (true) {
                    val stale = rawReader.acquireNextImage() ?: break
                    stale.close()
                }
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort stale RAW drain")
            }

            val collectedFrames = mutableListOf<CapturedRawFrame>()
            var dngCaptured = false

            fun tryFinishOrPair() {
                while (collectedFrames.size < count && !finished.get()) {
                    val pair = synchronized(pendingLock) {
                        popMatchedPairLocked(
                            images = pendingImages,
                            results = pendingResults,
                            imageTimestamp = { it.timestamp },
                            resultTimestamp = { it.get(CaptureResult.SENSOR_TIMESTAMP) },
                            onDiscardImage = { stale -> safeClose { stale.close() } }
                        )
                    } ?: break
                    val [img, res] = pair
                    img.use { frameImage ->
                        val ctxChars = captureCtxRef.get()?.characteristics
                        val dngBytes = if (includeDng && !dngCaptured && collectedFrames.isEmpty()) {
                            dngCaptured = true
                            val physChars = RawSensorMetadataExtractor.resolveActivePhysicalCharacteristics(
                                cameraManager,
                                ctxChars,
                                res
                            )
                            if (physChars != null) {
                                OrganicRawCaptureHelper.encodeDngBytes(
                                    physChars,
                                    res,
                                    frameImage,
                                    jpegOrientation
                                )
                            } else {
                                null
                            }
                        } else {
                            null
                        }
                        val buffer = try {
                            OrganicRawCaptureHelper.copyRawImageToBuffer(frameImage)
                        } catch (oom: OutOfMemoryError) {
                            Timber.e(oom, "OOM copying RAW_SENSOR frame")
                            null
                        } catch (e: IllegalStateException) {
                            Timber.w(e, "Failed to copy RAW_SENSOR frame")
                            null
                        } catch (e: java.nio.BufferUnderflowException) {
                            Timber.w(e, "Failed to copy RAW_SENSOR frame")
                            null
                        }
                        if (buffer == null) {
                            finished.set(true)
                            rawReader.setOnImageAvailableListener(null, null)
                            synchronized(pendingLock) { drainPendingLocked() }
                            rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                            return
                        }
                        collectedFrames.add(CapturedRawFrame(buffer = buffer, result = res, dngBytes = dngBytes))
                        onBurstProgress(collectedFrames.size.toFloat() / count.toFloat())
                    }
                }
                if (collectedFrames.size >= count && !rawDeferred.isCompleted) {
                    finished.set(true)
                    rawReader.setOnImageAvailableListener(null, null)
                    rawDeferred.complete(collectedFrames.toList())
                }
            }

            rawReader.setOnImageAvailableListener({ reader ->
                val img = try {
                    reader.acquireNextImage()
                } catch (e: IllegalStateException) {
                    Timber.w(e, "Failed to acquire RAW_SENSOR image")
                    null
                } ?: return@setOnImageAvailableListener
                if (finished.get() || rawDeferred.isCompleted) {
                    img.close()
                    return@setOnImageAvailableListener
                }
                synchronized(pendingLock) {
                    if (finished.get() || rawDeferred.isCompleted) {
                        img.close()
                        return@setOnImageAvailableListener
                    }
                    pendingImages.add(img)
                }
                tryFinishOrPair()
            }, localHandler)

            val callback = object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    if (finished.get() || rawDeferred.isCompleted) return
                    synchronized(pendingLock) {
                        if (finished.get() || rawDeferred.isCompleted) return
                        pendingResults.add(result)
                    }
                    tryFinishOrPair()
                }

                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: CaptureFailure
                ) {
                    if (!rawDeferred.isCompleted) {
                        finished.set(true)
                        rawReader.setOnImageAvailableListener(null, null)
                        synchronized(pendingLock) { drainPendingLocked() }
                        rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                    }
                }

                override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                    if (!rawDeferred.isCompleted) {
                        finished.set(true)
                        rawReader.setOnImageAvailableListener(null, null)
                        synchronized(pendingLock) { drainPendingLocked() }
                        rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                    }
                }
            }

            runCatching {
                val requests = List(count) {
                    device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                        addTarget(rawSurface)
                        CaptureRequestConfigurator.applyStillCaptureParams(this, config)
                        set(
                            CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,
                            CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON
                        )
                    }.build()
                }
                if (requests.size == 1) {
                    stdSession.capture(requests[0], callback, localHandler)
                } else {
                    stdSession.captureBurst(requests, callback, localHandler)
                }
            }.onFailure { err ->
                Timber.w(err, "Failed to submit RAW_SENSOR burst")
                finished.set(true)
                rawReader.setOnImageAvailableListener(null, null)
                synchronized(pendingLock) { drainPendingLocked() }
                if (!rawDeferred.isCompleted) rawDeferred.complete(null)
            }
        }
        if (!posted) {
            rawDeferred.complete(null)
        }

        val frames = try {
            withTimeoutOrNull(CAPTURE_TIMEOUT_MS.milliseconds) { rawDeferred.await() }
        } finally {
            finished.set(true)
            onActiveBurstChanged(null)
            rawDeferred.cancel()
            val cleanedOnHandler = host.postIfAlive {
                safeClose { attachedReaderRef.get()?.setOnImageAvailableListener(null, null) }
                synchronized(pendingLock) { drainPendingLocked() }
            }
            if (!cleanedOnHandler) {
                safeClose { attachedReaderRef.get()?.setOnImageAvailableListener(null, null) }
                synchronized(pendingLock) { drainPendingLocked() }
            }
        }
        val captureCtx = captureCtxRef.get() ?: return null
        if (frames.isNullOrEmpty()) return null
        return withContext(defaultDispatcher) {
            OrganicRawCaptureHelper.developOrganicFrames(
                cameraManager = cameraManager,
                logicalChars = captureCtx.characteristics,
                frames = frames,
                activeLens = captureCtx.activeLens,
                currentZoomRatio = captureCtx.zoomRatio,
                jpegOrientationDegrees = captureCtx.jpegOrientationDegrees,
                gpuProcessor = organicGpuProcessor
            )
        }
    }

    private inline fun safeClose(action: () -> Unit) {
        try {
            action()
        } catch (e: CameraAccessException) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        }
    }

    internal companion object {
        const val CAPTURE_TIMEOUT_MS = 8_000L
        const val MAX_ORGANIC_RAW_FRAMES = 5

        /**
         * Pairs head image & result by sensor timestamp, discarding stale unmatched heads.
         */
        inline fun <I, R> popMatchedPairLocked(
            images: MutableList<I>,
            results: MutableList<R>,
            imageTimestamp: (I) -> Long,
            resultTimestamp: (R) -> Long?,
            onDiscardImage: (I) -> Unit
        ): Pair<I, R>? {
            while (images.isNotEmpty() && results.isNotEmpty()) {
                val img = images.first()
                val res = results.first()
                val resTs = resultTimestamp(res)
                if (resTs == null) {
                    images.removeAt(0)
                    results.removeAt(0)
                    return img to res
                }
                val imgTs = imageTimestamp(img)
                when {
                    imgTs == resTs -> {
                        images.removeAt(0)
                        results.removeAt(0)
                        return img to res
                    }
                    imgTs < resTs -> {
                        images.removeAt(0)
                        onDiscardImage(img)
                    }
                    else -> {
                        results.removeAt(0)
                    }
                }
            }
            return null
        }
    }
}
