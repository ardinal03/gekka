package com.aex.noctis.engine.camera

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import com.aex.noctis.domain.camera.LensSelectionPolicy
import com.aex.noctis.domain.model.CameraSessionState
import com.aex.noctis.domain.model.DeviceCameraCapabilities
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.ExtensionMode
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.ProOverrides
import com.aex.noctis.domain.model.SceneMetrics
import com.aex.noctis.domain.repository.CameraGateway
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.math.abs

/**
 * Adaptive Galaxy Flagship Camera2 Engine implementing `:domain`'s [CameraGateway].
 * - Runs exclusively on a dedicated background [HandlerThread].
 * - Supports multi-lens optical zoom (`0.6x..10x` + Selfie) via Android 12+ `CONTROL_ZOOM_RATIO`.
 * - Uses Camera2 Extensions (`NIGHT`, `BOKEH`, `HDR`) when available with seamless automatic fallback
 *   to standard `CameraCaptureSession`.
 * - Emits throttled (`<= 2 Hz`) [SceneMetrics] for `SmartHintEvaluator`.
 */
class CameraEngine(
    private val cameraManager: CameraManager,
    private val prober: CameraCapabilityProber = CameraCapabilityProber(cameraManager)
) : CameraGateway {

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraExecutor: Executor? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var extensionSession: CameraExtensionSession? = null
    private var imageReader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewWidth: Int = 1440
    private var previewHeight: Int = 1080
    private var activeCameraId: String? = null
    private var sensorActiveArray: Rect? = null

    private var activeLens: LensType = LensType.WIDE
    private var requestedExtension: ExtensionMode = ExtensionMode.AUTO
    private var activeExtension: ExtensionMode = ExtensionMode.AUTO
    private var exposureOffset: Int = 0
    private var reduceEdgeSharpening: Boolean = true
    private var flashMode: FlashMode = FlashMode.OFF
    private var proOverrides: ProOverrides = ProOverrides()
    private var pendingAfRegion: MeteringRectangle? = null
    private var lastMetricsEmitMs: Long = 0L

    @Volatile
    private var pendingCapture: CompletableDeferred<ByteArray?>? = null

    private val _capabilities = MutableStateFlow(
        DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)
    )
    override val capabilities: StateFlow<DeviceCameraCapabilities> = _capabilities.asStateFlow()

    private val _sessionState = MutableStateFlow<CameraSessionState>(CameraSessionState.Idle)
    override val sessionState: StateFlow<CameraSessionState> = _sessionState.asStateFlow()

    private val _sceneMetrics = MutableStateFlow(SceneMetrics())
    override val sceneMetrics: StateFlow<SceneMetrics> = _sceneMetrics.asStateFlow()

    override fun probeCapabilities(deviceIdentity: DeviceIdentity): DeviceCameraCapabilities {
        val caps = prober.probe(deviceIdentity)
        _capabilities.value = caps
        return caps
    }

    fun attachPreviewSurface(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        ensureThreadStarted()
        cameraHandler?.post {
            previewSurfaceTexture = surfaceTexture
            previewWidth = width.coerceAtLeast(320)
            previewHeight = height.coerceAtLeast(240)
            openOrReconfigureLocked()
        }
    }

    fun detachPreviewSurface() {
        cameraHandler?.post {
            closeSessionAndDeviceLocked()
            previewSurface?.release()
            previewSurface = null
            previewSurfaceTexture = null
            _sessionState.value = CameraSessionState.Idle
        }
    }

    override fun setLens(lens: LensType) {
        ensureThreadStarted()
        cameraHandler?.post {
            val resolved = LensSelectionPolicy.resolveLens(lens, activeLens, _capabilities.value)
            val switchingFacing = (resolved == LensType.FRONT) != (activeLens == LensType.FRONT)
            activeLens = resolved
            if (switchingFacing) {
                openOrReconfigureLocked()
            } else {
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setExtensionMode(mode: ExtensionMode) {
        ensureThreadStarted()
        cameraHandler?.post {
            val resolved = LensSelectionPolicy.resolveExtension(mode, _capabilities.value)
            if (resolved != requestedExtension) {
                requestedExtension = resolved
                if (cameraDevice != null && previewSurfaceTexture != null) {
                    configureCaptureSessionLocked(cameraDevice!!)
                }
            }
        }
    }

    override fun setExposureOffset(evSteps: Int) {
        cameraHandler?.post {
            val range = _capabilities.value.exposureCompRange
            exposureOffset = evSteps.coerceIn(range.first, range.last)
            updateRepeatingRequestLocked()
        }
    }

    override fun setReduceEdgeSharpening(enabled: Boolean) {
        cameraHandler?.post {
            reduceEdgeSharpening = enabled
            updateRepeatingRequestLocked()
        }
    }

    override fun setFlashMode(mode: FlashMode) {
        cameraHandler?.post {
            flashMode = mode
            updateRepeatingRequestLocked()
        }
    }

    override fun setProOverrides(overrides: ProOverrides) {
        cameraHandler?.post {
            proOverrides = overrides
            updateRepeatingRequestLocked()
        }
    }

    override fun triggerTapToFocus(normalizedX: Float, normalizedY: Float) {
        cameraHandler?.post {
            val array = sensorActiveArray ?: return@post
            val cx = (normalizedX.coerceIn(0f, 1f) * array.width()).toInt()
            val cy = (normalizedY.coerceIn(0f, 1f) * array.height()).toInt()
            val half = (minOf(array.width(), array.height()) * 0.08f).toInt().coerceAtLeast(64)
            val rect = Rect(
                (cx - half).coerceIn(0, array.width() - 1),
                (cy - half).coerceIn(0, array.height() - 1),
                (cx + half).coerceIn(1, array.width()),
                (cy + half).coerceIn(1, array.height())
            )
            pendingAfRegion = MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX - 1)
            updateRepeatingRequestLocked()
        }
    }

    override suspend fun captureJpegBytes(): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        pendingCapture?.cancel()
        pendingCapture = deferred

        cameraHandler?.post {
            val device = cameraDevice
            val readerSurface = imageReader?.surface
            if (device == null || readerSurface == null) {
                deferred.complete(null)
                return@post
            }

            runCatching {
                val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(readerSurface)
                    applyCommonRequestParams(this)
                }

                val extSession = extensionSession
                val stdSession = captureSession
                when {
                    extSession != null -> extSession.capture(
                        captureBuilder.build(),
                        cameraExecutor!!,
                        object : CameraExtensionSession.ExtensionCaptureCallback() {
                            override fun onCaptureFailed(session: CameraExtensionSession, request: CaptureRequest) {
                                deferred.complete(null)
                            }
                        }
                    )
                    stdSession != null -> stdSession.capture(
                        captureBuilder.build(),
                        null,
                        cameraHandler
                    )
                    else -> deferred.complete(null)
                }
            }.onFailure {
                deferred.complete(null)
            }
        } ?: deferred.complete(null)

        return withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { deferred.await() }
            .also { if (pendingCapture === deferred) pendingCapture = null }
    }

    override fun release() {
        cameraHandler?.post {
            closeSessionAndDeviceLocked()
            previewSurface?.release()
            previewSurface = null
            previewSurfaceTexture = null
            _sessionState.value = CameraSessionState.Idle
        }
        cameraThread?.quitSafely()
        cameraThread = null
        cameraHandler = null
        cameraExecutor = null
    }

    private fun ensureThreadStarted() {
        if (cameraThread != null) return
        val thread = HandlerThread(CAMERA_THREAD_NAME).apply { start() }
        val handler = Handler(thread.looper)
        cameraThread = thread
        cameraHandler = handler
        cameraExecutor = Executor { runnable -> handler.post(runnable) }
    }

    @SuppressLint("MissingPermission")
    private fun openOrReconfigureLocked() {
        val st = previewSurfaceTexture ?: return
        val caps = _capabilities.value
        val targetCameraId = if (activeLens == LensType.FRONT) {
            caps.frontCameraId ?: caps.backCameraId
        } else {
            caps.backCameraId ?: caps.frontCameraId
        } ?: run {
            _sessionState.value = CameraSessionState.Error("No camera available on device.")
            return
        }

        if (cameraDevice != null && activeCameraId == targetCameraId) {
            configureCaptureSessionLocked(cameraDevice!!)
            return
        }

        closeSessionAndDeviceLocked()
        activeCameraId = targetCameraId
        _sessionState.value = CameraSessionState.Opening

        val chars = runCatching { cameraManager.getCameraCharacteristics(targetCameraId) }.getOrNull()
        sensorActiveArray = chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val previewSize = chooseOptimalSize(chars, SurfaceTexture::class.java, previewWidth, previewHeight)
        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        previewSurface?.release()
        previewSurface = Surface(st)

        val captureSize = chooseStillCaptureSize(chars)
        imageReader?.close()
        imageReader = ImageReader.newInstance(
            captureSize.width,
            captureSize.height,
            ImageFormat.JPEG,
            MAX_STILL_IMAGES
        ).apply {
            setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    pendingCapture?.complete(bytes)
                } catch (_: Throwable) {
                    pendingCapture?.complete(null)
                } finally {
                    image.close()
                }
            }, cameraHandler)
        }

        runCatching {
            cameraManager.openCamera(
                targetCameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        configureCaptureSessionLocked(camera)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        closeSessionAndDeviceLocked()
                        _sessionState.value = CameraSessionState.Idle
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        closeSessionAndDeviceLocked()
                        _sessionState.value = CameraSessionState.Error("Camera2 error ($error)")
                    }
                },
                cameraHandler
            )
        }.onFailure { err ->
            _sessionState.value = CameraSessionState.Error(err.message ?: "Camera permission or open error")
        }
    }

    private fun configureCaptureSessionLocked(camera: CameraDevice) {
        closeSessionsOnlyLocked()
        val prevSurface = previewSurface ?: return
        val stillSurface = imageReader?.surface ?: return
        val executor = cameraExecutor ?: return

        val extensionConstant = mapExtensionConstant(requestedExtension)
        val canUseExtension = activeLens != LensType.FRONT &&
            extensionConstant != null &&
            isExtensionSupportedOnCamera(camera.id, extensionConstant)

        if (canUseExtension) {
            val outputs = listOf(OutputConfiguration(prevSurface), OutputConfiguration(stillSurface))
            val extConfig = ExtensionSessionConfiguration(
                extensionConstant,
                outputs,
                executor,
                object : CameraExtensionSession.StateCallback() {
                    override fun onConfigured(session: CameraExtensionSession) {
                        extensionSession = session
                        activeExtension = requestedExtension
                        updateRepeatingRequestLocked()
                    }

                    override fun onConfigureFailed(session: CameraExtensionSession) {
                        // Graceful fallback to standard Camera2 session
                        configureStandardSessionLocked(camera, prevSurface, stillSurface, executor)
                    }
                }
            )
            runCatching { camera.createExtensionSession(extConfig) }
                .onFailure { configureStandardSessionLocked(camera, prevSurface, stillSurface, executor) }
        } else {
            configureStandardSessionLocked(camera, prevSurface, stillSurface, executor)
        }
    }

    private fun configureStandardSessionLocked(
        camera: CameraDevice,
        prevSurface: Surface,
        stillSurface: Surface,
        executor: Executor
    ) {
        val outputs = listOf(OutputConfiguration(prevSurface), OutputConfiguration(stillSurface))
        val sessionConfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            outputs,
            executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    activeExtension = ExtensionMode.AUTO
                    updateRepeatingRequestLocked()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    _sessionState.value = CameraSessionState.Error("Failed to configure Camera2 session.")
                }
            }
        )
        runCatching { camera.createCaptureSession(sessionConfig) }
            .onFailure { err ->
                _sessionState.value = CameraSessionState.Error(err.message ?: "Session creation error.")
            }
    }

    private fun updateRepeatingRequestLocked() {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        val zoomRatio = LensSelectionPolicy.resolveZoomRatio(activeLens, _capabilities.value)

        runCatching {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                applyCommonRequestParams(this)
            }

            val extSession = extensionSession
            val stdSession = captureSession
            when {
                extSession != null -> extSession.setRepeatingRequest(
                    builder.build(),
                    cameraExecutor!!,
                    object : CameraExtensionSession.ExtensionCaptureCallback() {}
                )
                stdSession != null -> stdSession.setRepeatingRequest(
                    builder.build(),
                    previewCaptureCallback,
                    cameraHandler
                )
            }
            _sessionState.value = CameraSessionState.Active(
                activeLens = activeLens,
                activeExtension = activeExtension,
                zoomRatio = zoomRatio
            )
        }
    }

    private fun applyCommonRequestParams(builder: CaptureRequest.Builder) {
        val zoomRatio = LensSelectionPolicy.resolveZoomRatio(activeLens, _capabilities.value)
        builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, zoomRatio)
        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, exposureOffset)

        if (_capabilities.value.supportsOpticalStabilization) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }

        if (reduceEdgeSharpening) {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
        }

        when (flashMode) {
            FlashMode.OFF -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            }
            FlashMode.AUTO -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
            }
            FlashMode.ON -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
            }
        }

        pendingAfRegion?.let { region ->
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(region))
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
        }

        if (proOverrides.enabled) {
            val iso = proOverrides.iso
            val shutter = proOverrides.shutterTimeNanos
            if (iso != null || shutter != null) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                iso?.let { builder.set(CaptureRequest.SENSOR_SENSITIVITY, it) }
                shutter?.let { builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, it) }
            }
            proOverrides.manualFocusDiopters?.let { focus ->
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus)
            }
        }

        builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE)
    }

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = System.currentTimeMillis()
            if (now - lastMetricsEmitMs < METRICS_THROTTLE_MS) return
            lastMetricsEmitMs = now

            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
            val focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0.5f
            val zoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO) ?: activeLens.nominalZoom
            val faces = result.get(CaptureResult.STATISTICS_FACES)
            val sensorArea = sensorActiveArray?.let { it.width().toFloat() * it.height().toFloat() } ?: 1f
            val largestFaceRatio = faces?.maxOfOrNull { face ->
                val bounds = face.bounds
                ((bounds.width().toFloat() * bounds.height().toFloat()) / sensorArea).coerceIn(0f, 1f)
            } ?: 0f

            // Estimate normalized scene brightness from ISO (lower ISO = brighter scene)
            val estBrightness = (1f - ((iso - 50f) / 3200f)).coerceIn(0.05f, 1.0f)

            _sceneMetrics.value = SceneMetrics(
                iso = iso,
                aeBrightness = estBrightness,
                faceCount = faces?.size ?: 0,
                largestFaceAreaRatio = largestFaceRatio,
                focusDistanceDiopters = focusDiopters,
                currentZoomRatio = zoom,
                activeLens = activeLens
            )
        }
    }

    private fun closeSessionsOnlyLocked() {
        runCatching { extensionSession?.close() }
        extensionSession = null
        runCatching { captureSession?.close() }
        captureSession = null
    }

    private fun closeSessionAndDeviceLocked() {
        closeSessionsOnlyLocked()
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        activeCameraId = null
    }

    private fun mapExtensionConstant(mode: ExtensionMode): Int? = when (mode) {
        ExtensionMode.NIGHT -> CameraExtensionCharacteristics.EXTENSION_NIGHT
        ExtensionMode.BOKEH -> CameraExtensionCharacteristics.EXTENSION_BOKEH
        ExtensionMode.HDR -> CameraExtensionCharacteristics.EXTENSION_HDR
        ExtensionMode.AUTO -> null
    }

    private fun isExtensionSupportedOnCamera(cameraId: String, extension: Int): Boolean =
        runCatching {
            extension in cameraManager.getCameraExtensionCharacteristics(cameraId).supportedExtensions
        }.getOrDefault(false)

    private fun chooseOptimalSize(
        chars: CameraCharacteristics?,
        targetClass: Class<*>,
        targetWidth: Int,
        targetHeight: Int
    ): Size {
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val choices = map?.getOutputSizes(targetClass) ?: return Size(1920, 1440)
        val targetRatio = maxOf(targetWidth, targetHeight).toFloat() / minOf(targetWidth, targetHeight).toFloat()
        return choices
            .filter { it.width <= 2560 && it.height <= 2560 }
            .minByOrNull { size ->
                val ratio = maxOf(size.width, size.height).toFloat() / minOf(size.width, size.height).toFloat()
                abs(ratio - targetRatio) * 1000f + abs(size.width - maxOf(targetWidth, targetHeight)) * 0.05f
            } ?: choices.first()
    }

    private fun chooseStillCaptureSize(chars: CameraCharacteristics?): Size {
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val choices = map?.getOutputSizes(ImageFormat.JPEG) ?: return Size(4000, 3000)
        // Prefer crisp 12MP (4:3) binned flagship output (<= 4096 edge) for fast GPU grading & optimal S25U dynamic range
        return choices
            .filter { maxOf(it.width, it.height) <= 4096 }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: choices.minByOrNull { abs(maxOf(it.width, it.height) - 4000) }
            ?: Size(4000, 3000)
    }

    companion object {
        private const val CAMERA_THREAD_NAME = "NoctisCameraThread"
        private const val METRICS_THROTTLE_MS = 500L
        private const val CAPTURE_TIMEOUT_MS = 6_000L
        private const val MAX_STILL_IMAGES = 2
    }
}
