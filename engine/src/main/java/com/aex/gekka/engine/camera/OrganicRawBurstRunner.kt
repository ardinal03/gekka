package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.engine.shader.OrganicRawGpuProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

/**
 * Executes multi-frame `RAW_SENSOR` burst captures and hands frames off to [OrganicRawCaptureHelper].
 */
internal class OrganicRawBurstRunner(
    private val cameraManager: CameraManager,
    private val defaultDispatcher: CoroutineDispatcher,
    private val host: CameraCaptureCoordinator.CaptureHost,
    private val organicGpuProcessor: OrganicRawGpuProcessor
) {

    suspend fun capture(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? {
        val count = frameCount.coerceIn(1, MAX_ORGANIC_RAW_FRAMES)
        val rawDeferred = CompletableDeferred<List<CapturedRawFrame>?>()
        val config = host.currentRequestConfig()
        val activeZoom = config.zoomRatio
        val activeLensSnapshot = host.activeLens
        val jpegOrientation = config.jpegOrientationDegrees

        val pendingLock = Any()
        // Guarded by pendingLock
        val pendingImages = mutableListOf<Image>()
        var attachedReader: ImageReader? = null

        fun drainPendingImages() {
            synchronized(pendingLock) {
                pendingImages.forEach { safeClose { it.close() } }
                pendingImages.clear()
            }
        }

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
            attachedReader = rawReader

            try {
                while (true) {
                    val stale = rawReader.acquireNextImage() ?: break
                    stale.close()
                }
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort stale RAW drain")
            }

            val pendingResults = mutableListOf<TotalCaptureResult>()
            val collectedFrames = mutableListOf<CapturedRawFrame>()
            var dngCaptured = false

            fun tryFinishOrPair() {
                while (collectedFrames.size < count) {
                    val img = synchronized(pendingLock) {
                        if (pendingImages.isNotEmpty() && pendingResults.isNotEmpty()) {
                            pendingImages.removeAt(0)
                        } else {
                            null
                        }
                    } ?: break
                    val res = pendingResults.removeAt(0)
                    img.use { frameImage ->
                        val dngBytes = if (includeDng && !dngCaptured && collectedFrames.isEmpty()) {
                            dngCaptured = true
                            val physChars = RawSensorMetadataExtractor.resolveActivePhysicalCharacteristics(
                                cameraManager,
                                host.activeCharacteristics,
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
                        val buffer = OrganicRawCaptureHelper.copyRawImageToBuffer(frameImage)
                        collectedFrames.add(CapturedRawFrame(buffer = buffer, result = res, dngBytes = dngBytes))
                        onBurstProgress(collectedFrames.size.toFloat() / count.toFloat())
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
                synchronized(pendingLock) {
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
                        drainPendingImages()
                        rawDeferred.complete(if (collectedFrames.isNotEmpty()) collectedFrames.toList() else null)
                    }
                }

                override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                    if (!rawDeferred.isCompleted) {
                        rawReader.setOnImageAvailableListener(null, null)
                        drainPendingImages()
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
                rawReader.setOnImageAvailableListener(null, null)
                drainPendingImages()
                if (!rawDeferred.isCompleted) rawDeferred.complete(null)
            }
        }
        if (!posted) {
            rawDeferred.complete(null)
        }

        val frames = try {
            withTimeoutOrNull(CAPTURE_TIMEOUT_MS.milliseconds) { rawDeferred.await() }
        } finally {
            safeClose { attachedReader?.setOnImageAvailableListener(null, null) }
            drainPendingImages()
        }
        if (frames.isNullOrEmpty()) return null
        return withContext(defaultDispatcher) {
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

    private inline fun safeClose(action: () -> Unit) {
        try {
            action()
        } catch (e: CameraAccessException) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        }
    }

    private companion object {
        const val CAPTURE_TIMEOUT_MS = 8_000L
        const val MAX_ORGANIC_RAW_FRAMES = 5
    }
}
