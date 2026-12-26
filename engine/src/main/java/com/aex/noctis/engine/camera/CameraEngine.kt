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
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.aex.noctis.domain.camera.AspectRatioCropMath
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

/**
 * Adaptive Galaxy Flagship Camera2 lifecycle orchestrator implementing `:domain`'s [CameraGateway].
 * Delegates sizing to [CameraSizeSelector], request building to [CaptureRequestConfigurator],
 * and scene metrics extraction to [SceneMetricsExtractor].
 * Hardened with [openGeneration] guards to prevent stale CameraDevice leaks on rapid switch/pause.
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
    private var sensorOrientationDegrees: Int = 90
    private var maxAfRegions: Int = 1
    @Volatile
    private var deviceRotationDegrees: Int = 0
    private var isSurfaceAttached: Boolean = false
    private var openGeneration: Long = 0L
    private var onPreviewBufferConfigured: ((Int, Int) -> Unit)? = null

    private var activeLens: LensType = LensType.WIDE
    private var requestedExtension: ExtensionMode = ExtensionMode.AUTO
    private var activeExtension: ExtensionMode = ExtensionMode.AUTO
    private var exposureOffset: Int = 0
    private var reduceEdgeSharpening: Boolean = true
    private var flashMode: FlashMode = FlashMode.OFF
    private var proOverrides: ProOverrides = ProOverrides()
    private var pendingAfRegion: MeteringRectangle? = null

    private val metricsExtractor = SceneMetricsExtractor()

    @Volatile
    private var pendingCapture: CompletableDeferred<ByteArray?>? = null

    private val _capabilities = MutableStateFlow(DeviceCameraCapabilities(null, null))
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

    fun setPreviewBufferListener(listener: ((uprightWidth: Int, uprightHeight: Int) -> Unit)?) {
        onPreviewBufferConfigured = listener
    }

    fun attachPreviewSurface(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        ensureThreadStarted()
        cameraHandler?.post {
            val w = width.coerceAtLeast(320)
            val h = height.coerceAtLeast(240)
            if (isSurfaceAttached && previewSurfaceTexture === surfaceTexture &&
                previewWidth == w && previewHeight == h && cameraDevice != null
            ) {
                return@post
            }
            previewSurfaceTexture = surfaceTexture
            previewWidth = w
            previewHeight = h
            isSurfaceAttached = true
            openOrReconfigureLocked()
        }
    }

    fun detachPreviewSurface() {
        cameraHandler?.post {
            isSurfaceAttached = false
            openGeneration++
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
                if (cameraDevice != null && isSurfaceAttached) {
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

    override fun setDeviceRotationDegrees(degrees: Int) {
        deviceRotationDegrees = ((degrees % 360) + 360) % 360
    }

    override fun triggerTapToFocus(normalizedX: Float, normalizedY: Float) {
        cameraHandler?.post {
            if (maxAfRegions <= 0) return@post
            if (proOverrides.enabled && proOverrides.manualFocusDiopters != null) return@post
            val array = sensorActiveArray ?: return@post
            pendingAfRegion = CaptureRequestConfigurator.buildMeteringRectangle(array, normalizedX, normalizedY)
            updateRepeatingRequestLocked()
            triggerSingleAfLockLocked()
        }
    }

    override suspend fun captureJpegBytes(): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        pendingCapture?.cancel()
        pendingCapture = deferred

        cameraHandler?.post {
            val device = cameraDevice
            val readerSurface = imageReader?.surface
            if (device == null || readerSurface == null || !isSurfaceAttached) {
                deferred.complete(null)
                return@post
            }

            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(readerSurface)
                    CaptureRequestConfigurator.applyStillCaptureParams(this, currentRequestConfig())
                }
                val extSession = extensionSession
                val stdSession = captureSession
                when {
                    extSession != null -> extSession.capture(
                        builder.build(),
                        cameraExecutor!!,
                        object : CameraExtensionSession.ExtensionCaptureCallback() {
                            override fun onCaptureFailed(session: CameraExtensionSession, request: CaptureRequest) {
                                deferred.complete(null)
                            }
                        }
                    )
                    stdSession != null -> stdSession.capture(builder.build(), null, cameraHandler)
                    else -> deferred.complete(null)
                }
            }.onFailure { deferred.complete(null) }
        } ?: deferred.complete(null)

        return withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { deferred.await() }
            .also { if (pendingCapture === deferred) pendingCapture = null }
    }

    override fun release() {
        cameraHandler?.post {
            isSurfaceAttached = false
            openGeneration++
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
        if (!isSurfaceAttached) return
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
        val generation = ++openGeneration
        _sessionState.value = CameraSessionState.Opening

        val chars = runCatching { cameraManager.getCameraCharacteristics(targetCameraId) }.getOrNull()
        sensorActiveArray = chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        sensorOrientationDegrees = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        maxAfRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0
        pendingAfRegion = null

        val previewSize = CameraSizeSelector.choosePreviewSize(chars, previewWidth, previewHeight)
        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        val swapped = sensorOrientationDegrees == 90 || sensorOrientationDegrees == 270
        val uprightW = if (swapped) previewSize.height else previewSize.width
        val uprightH = if (swapped) previewSize.width else previewSize.height
        onPreviewBufferConfigured?.invoke(uprightW, uprightH)
        previewSurface?.release()
        previewSurface = Surface(st)

        val captureSize = CameraSizeSelector.chooseStillCaptureSize(chars)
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
                        if (generation != openGeneration || !isSurfaceAttached) {
                            safeClose { camera.close() }
                            return
                        }
                        cameraDevice = camera
                        configureCaptureSessionLocked(camera)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        if (cameraDevice === camera) {
                            closeSessionAndDeviceLocked()
                            _sessionState.value = CameraSessionState.Idle
                        } else {
                            safeClose { camera.close() }
                        }
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        if (cameraDevice === camera || generation == openGeneration) {
                            closeSessionAndDeviceLocked()
                            _sessionState.value = CameraSessionState.Error("Camera2 error ($error)")
                        } else {
                            safeClose { camera.close() }
                        }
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
                        if (!isSurfaceAttached || cameraDevice !== camera) {
                            safeClose { session.close() }
                            return
                        }
                        extensionSession = session
                        activeExtension = requestedExtension
                        updateRepeatingRequestLocked()
                    }

                    override fun onConfigureFailed(session: CameraExtensionSession) {
                        if (isSurfaceAttached && cameraDevice === camera) {
                            configureStandardSessionLocked(camera, prevSurface, stillSurface, executor)
                        }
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
                    if (!isSurfaceAttached || cameraDevice !== camera) {
                        safeClose { session.close() }
                        return
                    }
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
        if (!isSurfaceAttached) return
        val config = currentRequestConfig()

        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, config)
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
                zoomRatio = config.zoomRatio
            )
        } catch (_: Exception) {
            // Session may have been closed mid-reconfigure; next openOrReconfigureLocked recovers cleanly
        }
    }

    private fun triggerSingleAfLockLocked() {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        val stdSession = captureSession ?: return
        try {
            val afBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, currentRequestConfig())
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
            }
            stdSession.capture(afBuilder.build(), null, cameraHandler)
        } catch (_: Exception) {
            // Ignore transient AF trigger failures during lens or session switches
        }
    }

    private fun currentRequestConfig(): RequestConfigSnapshot = RequestConfigSnapshot(
        zoomRatio = LensSelectionPolicy.resolveZoomRatio(activeLens, _capabilities.value),
        exposureOffset = exposureOffset,
        supportsOis = _capabilities.value.supportsOpticalStabilization,
        reduceEdgeSharpening = reduceEdgeSharpening,
        flashMode = flashMode,
        proOverrides = proOverrides,
        afRegion = if (maxAfRegions > 0) pendingAfRegion else null,
        jpegOrientationDegrees = AspectRatioCropMath.computeJpegOrientation(
            sensorOrientationDegrees = sensorOrientationDegrees,
            deviceRotationDegrees = deviceRotationDegrees,
            isFrontFacing = activeLens == LensType.FRONT
        )
    )

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            metricsExtractor.extractIfDue(result, sensorActiveArray, activeLens)?.let { metrics ->
                _sceneMetrics.value = metrics
            }
        }
    }

    private fun closeSessionsOnlyLocked() {
        safeClose { extensionSession?.close() }
        extensionSession = null
        safeClose { captureSession?.close() }
        captureSession = null
    }

    private fun closeSessionAndDeviceLocked() {
        closeSessionsOnlyLocked()
        safeClose { cameraDevice?.close() }
        cameraDevice = null
        safeClose { imageReader?.close() }
        imageReader = null
        activeCameraId = null
    }

    private inline fun safeClose(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            // Best-effort Camera2 resource teardown
        }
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

    companion object {
        private const val CAMERA_THREAD_NAME = "NoctisCameraThread"
        private const val CAPTURE_TIMEOUT_MS = 6_000L
        private const val MAX_STILL_IMAGES = 2
    }
}
