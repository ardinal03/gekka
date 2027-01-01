package com.aex.gekka.engine.camera

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.SceneMetrics
import com.aex.gekka.domain.repository.CameraGateway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.concurrent.Executor

/**
 * Hardened adaptive Galaxy Flagship Camera2 lifecycle orchestrator implementing [CameraGateway]:
 * - Synchronized `HandlerThread` lifecycle (zero `cameraExecutor!!` NPEs, preserves startup settings).
 * - Serialized `captureMutex` JPEG capture with failure callbacks & 15s Night Extension timeout.
 * - Per-active-camera capability probing (safe front/back OIS, ISO/shutter/EV, AF/AE regions).
 * - Extension-compliant stream sizes & `availableCaptureRequestKeys` filtering.
 * - Sensor-oriented tap-to-focus with automatic `CONTROL_AF_TRIGGER_CANCEL` recovery after 4s.
 */
class CameraEngine(
    private val cameraManager: CameraManager,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : CameraGateway {

    private val prober = CameraCapabilityProber(cameraManager)
    private val threadController = CameraThreadController()

    private var cameraDevice: CameraDevice? = null
    @Volatile
    private var captureSession: CameraCaptureSession? = null
    @Volatile
    private var extensionSession: CameraExtensionSession? = null
    private var closingExtensionSession: CameraExtensionSession? = null
    @Volatile
    private var activeExtensionKeys: Set<CaptureRequest.Key<*>>? = null
    private var imageReader: ImageReader? = null
    private var rawImageReader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewWidth: Int = 1440
    private var previewHeight: Int = 1080
    private var uprightPreviewWidth: Int = 1080
    private var uprightPreviewHeight: Int = 1440
    private var activeCameraId: String? = null
    private var activeCharacteristics: CameraCharacteristics? = null
    private var characteristicsSnapshot = CameraCharacteristicsSnapshot()

    @Volatile
    private var deviceRotationDegrees: Int = 0
    @Volatile
    private var targetVideoFps: Int? = null
    @Volatile
    private var isVideoMode: Boolean = false
    @Volatile
    private var videoStabilizationEnabled: Boolean = true
    @Volatile
    private var organicRawEnabled: Boolean = false
    private var isSurfaceAttached: Boolean = false
    private var openGeneration: Long = 0L
    private var sessionGeneration: Long = 0L
    private var configuringExtension: ExtensionMode? = null
    private var failedExtension: ExtensionMode? = null
    private var streamsBuiltForExtension: ExtensionMode = ExtensionMode.AUTO
    private var isClosingExtensionSession: Boolean = false
    private var pendingReconfigureAfterClose: Boolean = false
    private var pendingCameraReopenAfterClose: Boolean = false
    private var lastAppliedRequestConfig: RequestConfigSnapshot? = null
    private var lastExtRepeatingMs: Long = 0L
    @Volatile
    private var onPreviewBufferConfigured: ((Int, Int, Boolean) -> Unit)? = null
    @Volatile
    private var onSessionActive: (() -> Unit)? = null

    private val deferredExtRepeatingRunnable = Runnable {
        updateRepeatingRequestLocked(force = true)
    }

    private val extCloseWatchdogRunnable = Runnable {
        onExtensionSessionClosedLocked()
    }

    @Volatile
    private var activeLens: LensType = LensType.WIDE
    @Volatile
    private var customZoomRatio: Float? = null
    @Volatile
    private var requestedExtension: ExtensionMode = ExtensionMode.AUTO
    @Volatile
    private var activeExtension: ExtensionMode = ExtensionMode.AUTO
    @Volatile
    private var exposureOffset: Int = 0
    @Volatile
    private var reduceEdgeSharpening: Boolean = true
    @Volatile
    private var flashMode: FlashMode = FlashMode.OFF
    @Volatile
    private var proOverrides: ProOverrides = ProOverrides()
    private var lastMeteredIso: Int = CaptureRequestConfigurator.FALLBACK_MANUAL_ISO
    private var lastMeteredExposureNanos: Long = CaptureRequestConfigurator.FALLBACK_MANUAL_SHUTTER_NANOS

    private val metricsExtractor = SceneMetricsExtractor()

    private val afMeteringController = CameraAfMeteringController(
        object : CameraAfMeteringController.Host {
            override val characteristics: CameraCharacteristicsSnapshot get() = characteristicsSnapshot
            override val uprightPreviewWidth: Int get() = this@CameraEngine.uprightPreviewWidth
            override val uprightPreviewHeight: Int get() = this@CameraEngine.uprightPreviewHeight
            override val activeLens: LensType get() = this@CameraEngine.activeLens
            override val proOverrides: ProOverrides get() = this@CameraEngine.proOverrides
            override val cameraDevice: CameraDevice? get() = this@CameraEngine.cameraDevice
            override val previewSurface: Surface? get() = this@CameraEngine.previewSurface
            override val captureSession: CameraCaptureSession? get() = this@CameraEngine.captureSession
            override val extensionSession: CameraExtensionSession? get() = this@CameraEngine.extensionSession
            override val activeExtensionKeys: Set<CaptureRequest.Key<*>>? get() = this@CameraEngine.activeExtensionKeys
            override val cameraHandler: Handler? get() = threadController.currentHandler
            override val cameraExecutor: Executor? get() = threadController.currentExecutor
            override fun hasManualProOverrides(): Boolean = this@CameraEngine.hasManualProOverrides()
            override fun postIfAlive(block: () -> Unit): Boolean = threadController.postIfAlive(block)
            override fun currentRequestConfig(): RequestConfigSnapshot = this@CameraEngine.currentRequestConfig()
            override fun updateRepeatingRequestLocked() = this@CameraEngine.updateRepeatingRequestLocked()
        }
    )

    private val captureCoordinator = CameraCaptureCoordinator(
        cameraManager = cameraManager,
        defaultDispatcher = defaultDispatcher,
        host = object : CameraCaptureCoordinator.CaptureHost {
            override val cameraDevice: CameraDevice? get() = this@CameraEngine.cameraDevice
            override val captureSession: CameraCaptureSession? get() = this@CameraEngine.captureSession
            override val extensionSession: CameraExtensionSession? get() = this@CameraEngine.extensionSession
            override val imageReader: ImageReader? get() = this@CameraEngine.imageReader
            override val rawImageReader: ImageReader? get() = this@CameraEngine.rawImageReader
            override val previewSurface: Surface? get() = this@CameraEngine.previewSurface
            override val activeCharacteristics: CameraCharacteristics? get() = this@CameraEngine.activeCharacteristics
            override val activeHasFlashUnit: Boolean get() = characteristicsSnapshot.hasFlashUnit
            override val activeLens: LensType get() = this@CameraEngine.activeLens
            override val activeExtension: ExtensionMode get() = this@CameraEngine.activeExtension
            override val flashMode: FlashMode get() = this@CameraEngine.flashMode
            override val proOverrides: ProOverrides get() = this@CameraEngine.proOverrides
            override val isSurfaceAttached: Boolean get() = this@CameraEngine.isSurfaceAttached
            override val cameraHandler: Handler? get() = threadController.currentHandler
            override val cameraExecutor: Executor? get() = threadController.currentExecutor
            override val isAeAfLocked: Boolean get() = afMeteringController.isAeAfLocked
            override var isAeLockSuspendedForEvDrag: Boolean
                get() = afMeteringController.isAeLockSuspendedForEvDrag
                set(value) { afMeteringController.isAeLockSuspendedForEvDrag = value }
            override fun currentRequestConfig(): RequestConfigSnapshot = this@CameraEngine.currentRequestConfig()
            override fun postIfAlive(block: () -> Unit): Boolean = threadController.postIfAlive(block)
            override fun updateRepeatingRequestLocked() = this@CameraEngine.updateRepeatingRequestLocked()
        }
    )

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

    fun setPreviewBufferListener(listener: ((uprightWidth: Int, uprightHeight: Int, isFront: Boolean) -> Unit)?) {
        onPreviewBufferConfigured = listener
    }

    fun setSessionActiveListener(listener: (() -> Unit)?) {
        onSessionActive = listener
    }

    fun attachPreviewSurface(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        threadController.postToCamera {
            val w = width.coerceAtLeast(320)
            val h = height.coerceAtLeast(240)
            val sameTexture = previewSurfaceTexture === surfaceTexture
            val sameSize = previewWidth == w && previewHeight == h
            val isOpeningOrOpen = cameraDevice != null || _sessionState.value == CameraSessionState.Opening
            if (isSurfaceAttached && sameTexture && sameSize && isOpeningOrOpen) {
                return@postToCamera
            }
            if (!sameTexture) {
                previewSurface?.release()
                previewSurface = null
            }
            previewSurfaceTexture = surfaceTexture
            previewWidth = w
            previewHeight = h
            isSurfaceAttached = true
            openOrReconfigureLocked(forceSurfaceRebuild = !sameTexture || !sameSize)
        }
    }

    fun detachPreviewSurface(expectedTexture: SurfaceTexture? = null) {
        threadController.postIfAlive {
            if (expectedTexture != null && previewSurfaceTexture !== expectedTexture) {
                return@postIfAlive
            }
            isSurfaceAttached = false
            openGeneration++
            sessionGeneration++
            afMeteringController.clearOnSurfaceDetached()
            closeSessionAndDeviceLocked()
            previewSurface?.release()
            previewSurface = null
            previewSurfaceTexture = null
            _sessionState.value = CameraSessionState.Idle
        }
    }

    override fun setLens(lens: LensType) {
        threadController.postToCamera {
            val previousLens = activeLens
            val resolved = LensSelectionPolicy.resolveLens(lens, previousLens, _capabilities.value)
            val wasFront = previousLens == LensType.FRONT
            val isNowFront = resolved == LensType.FRONT
            activeLens = resolved
            customZoomRatio = null
            afMeteringController.clearOnLensChange()

            if (!isSurfaceAttached) return@postToCamera
            val targetCameraId = resolveTargetCameraId(resolved)
            val alreadyOpeningSameCamera = cameraDevice == null &&
                _sessionState.value == CameraSessionState.Opening &&
                targetCameraId != null &&
                activeCameraId == targetCameraId
            if (wasFront != isNowFront || (cameraDevice == null && !alreadyOpeningSameCamera)) {
                if (extensionSession != null || isClosingExtensionSession) {
                    beginExtensionCloseForTransitionLocked(reopenCamera = true)
                } else {
                    openOrReconfigureLocked(forceSurfaceRebuild = true)
                }
            } else if (cameraDevice != null) {
                afMeteringController.cancelAfLockLocked()
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setZoomRatio(zoomRatio: Float) {
        if (!zoomRatio.isFinite()) return
        threadController.postIfAlive {
            if (activeLens == LensType.FRONT) return@postIfAlive
            val caps = _capabilities.value
            val minZ = caps.minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
            val maxZ = caps.maxZoomRatio.takeIf { it.isFinite() && it >= minZ }?.coerceAtMost(10f) ?: minZ
            val clamped = zoomRatio.coerceIn(minZ, maxZ)
            if (customZoomRatio == clamped) return@postIfAlive
            customZoomRatio = clamped
            updateRepeatingRequestLocked()
        }
    }

    override fun setExtensionMode(mode: ExtensionMode) {
        threadController.postToCamera {
            val resolved = LensSelectionPolicy.resolveExtension(mode, _capabilities.value)
            requestedExtension = resolved
            failedExtension = null
            reconcileSessionExtensionLocked()
        }
    }

    override fun setExposureOffset(evSteps: Int) {
        if (exposureOffset == evSteps) return
        exposureOffset = evSteps
        threadController.postIfAlive {
            updateRepeatingRequestLocked()
        }
    }

    override fun setReduceEdgeSharpening(enabled: Boolean) {
        if (reduceEdgeSharpening == enabled) return
        reduceEdgeSharpening = enabled
        threadController.postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setFlashMode(mode: FlashMode) {
        threadController.postToCamera {
            if (flashMode == mode) return@postToCamera
            flashMode = mode
            if (!isSurfaceAttached || cameraDevice == null) return@postToCamera
            if (!reconcileSessionExtensionLocked()) {
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setProOverrides(overrides: ProOverrides) {
        threadController.postToCamera {
            if (proOverrides == overrides) return@postToCamera
            proOverrides = overrides
            afMeteringController.clearOnProOverridesChanged(overrides)
            if (!isSurfaceAttached || cameraDevice == null) return@postToCamera
            if (!reconcileSessionExtensionLocked()) {
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setDeviceRotationDegrees(degrees: Int) {
        deviceRotationDegrees = ((degrees % 360) + 360) % 360
    }

    override fun setTargetVideoFps(fps: Int?) {
        val normalized = fps?.takeIf { it > 0 }
        if (targetVideoFps == normalized) return
        targetVideoFps = normalized
        threadController.postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setVideoMode(enabled: Boolean) {
        if (isVideoMode == enabled) return
        isVideoMode = enabled
        threadController.postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setVideoStabilizationEnabled(enabled: Boolean) {
        if (videoStabilizationEnabled == enabled) return
        videoStabilizationEnabled = enabled
        threadController.postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setOrganicRawEnabled(enabled: Boolean) {
        threadController.postIfAlive {
            if (organicRawEnabled == enabled) return@postIfAlive
            organicRawEnabled = enabled
            if (!isVideoMode && activeLens != LensType.FRONT && isSurfaceAttached && cameraDevice != null) {
                val device = cameraDevice ?: return@postIfAlive
                closeSessionsOnlyLocked()
                rebuildStreamsForCurrentConfigLocked()
                configureCaptureSessionLocked(device)
            }
        }
    }

    override fun triggerTapToFocus(normalizedX: Float, normalizedY: Float) {
        triggerTapToFocus(normalizedX, normalizedY, 0, 0)
    }

    override fun triggerTapToFocus(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        afMeteringController.triggerTapToFocus(normalizedX, normalizedY, viewportWidth, viewportHeight)
    }

    override fun canLockAeAf(): Boolean = afMeteringController.canLockAeAf()

    override fun lockAeAf(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        afMeteringController.lockAeAf(normalizedX, normalizedY, viewportWidth, viewportHeight)
    }

    override fun unlockAeAf() {
        afMeteringController.unlockAeAf()
    }

    override fun setAeLockSuspendedForEvDrag(suspended: Boolean) {
        afMeteringController.updateAeLockSuspendedForEvDrag(suspended)
    }

    override suspend fun captureJpegBytes(): ByteArray? = captureCoordinator.captureJpegBytes()

    override suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? = captureCoordinator.captureOrganicPhoto(frameCount, includeDng, onBurstProgress)

    override fun acquireSessionToken(): Long = threadController.acquireSessionToken()

    override fun releaseSession(token: Long) {
        if (threadController.isCurrentOwner(token)) {
            release()
        }
    }

    override fun release() {
        threadController.releaseAsync {
            isSurfaceAttached = false
            openGeneration++
            sessionGeneration++
            isVideoMode = false
            afMeteringController.resetOnRelease()
            closeSessionAndDeviceLocked()
            previewSurface?.release()
            previewSurface = null
            previewSurfaceTexture = null
            activeLens = LensType.WIDE
            customZoomRatio = null
            requestedExtension = ExtensionMode.AUTO
            activeExtension = ExtensionMode.AUTO
            failedExtension = null
            streamsBuiltForExtension = ExtensionMode.AUTO
            exposureOffset = 0
            flashMode = FlashMode.OFF
            proOverrides = ProOverrides()
            targetVideoFps = null
            captureCoordinator.resetOnRelease()
            _sessionState.value = CameraSessionState.Idle
        }
    }

    private fun resolveTargetCameraId(lens: LensType): String? {
        val caps = _capabilities.value
        return if (lens == LensType.FRONT) {
            caps.frontCameraId ?: caps.backCameraId
        } else {
            caps.backCameraId ?: caps.frontCameraId
        }
    }

    @SuppressLint("MissingPermission")
    private fun openOrReconfigureLocked(forceSurfaceRebuild: Boolean) {
        if (!isSurfaceAttached || previewSurfaceTexture == null) return
        val targetCameraId = resolveTargetCameraId(activeLens) ?: run {
            _sessionState.value = CameraSessionState.Error("No camera available on device.")
            return
        }

        val existingDevice = cameraDevice
        if (existingDevice != null && activeCameraId == targetCameraId) {
            if (forceSurfaceRebuild) {
                closeSessionsOnlyLocked()
                rebuildStreamsForCurrentConfigLocked()
            }
            configureCaptureSessionLocked(existingDevice)
            return
        }

        closeSessionAndDeviceLocked()
        activeCameraId = targetCameraId
        failedExtension = null
        val generation = ++openGeneration
        _sessionState.value = CameraSessionState.Opening

        val chars = runCatching { cameraManager.getCameraCharacteristics(targetCameraId) }.getOrNull()
        activeCharacteristics = chars
        characteristicsSnapshot = CameraCharacteristicsParser.parse(chars)
        afMeteringController.resetOnCharacteristicsChanged()
        rebuildStreamsForCurrentConfigLocked()

        val localHandler = threadController.currentHandler ?: return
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
                        // If Extension/Flash/Pro state changed while openCamera() was in flight,
                        // rebuild streams so createExtensionSession receives Extension-compliant sizes.
                        val desiredExt = effectiveSessionExtension()
                        val extConst = mapExtensionConstant(desiredExt)
                        val expectedStreamExt = if (extConst != null &&
                            isExtensionSupportedOnCamera(camera.id, extConst)
                        ) {
                            desiredExt
                        } else {
                            ExtensionMode.AUTO
                        }
                        if (streamsBuiltForExtension != expectedStreamExt) {
                            rebuildStreamsForCurrentConfigLocked()
                        }
                        configureCaptureSessionLocked(camera)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        if (cameraDevice === camera || generation == openGeneration) {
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
                localHandler
            )
        }.onFailure { err ->
            _sessionState.value = CameraSessionState.Error(err.message ?: "Camera permission or open error")
        }
    }

    private fun hasManualProOverrides(overrides: ProOverrides = proOverrides): Boolean =
        overrides.enabled && (
            overrides.iso != null ||
                overrides.shutterTimeNanos != null ||
                overrides.manualFocusDiopters != null ||
                overrides.whiteBalanceKelvin != null
            )

    private fun effectiveSessionExtension(): ExtensionMode {
        if (activeLens == LensType.FRONT ||
            flashMode != FlashMode.OFF ||
            hasManualProOverrides() ||
            (organicRawEnabled && !isVideoMode)
        ) {
            return ExtensionMode.AUTO
        }
        val requested = requestedExtension
        return if (requested != ExtensionMode.AUTO && requested == failedExtension) {
            ExtensionMode.AUTO
        } else {
            requested
        }
    }

    /**
     * Reconciles the active session with [effectiveSessionExtension].
     * Returns `true` if a session transition was triggered or queued.
     */
    private fun reconcileSessionExtensionLocked(): Boolean {
        val device = cameraDevice ?: return false
        if (!isSurfaceAttached) return false
        val desired = effectiveSessionExtension()
        val effectiveCurrent = configuringExtension ?: activeExtension

        if (isClosingExtensionSession) {
            pendingReconfigureAfterClose = true
            return true
        }
        if (desired == effectiveCurrent &&
            (extensionSession != null || captureSession != null || configuringExtension != null)
        ) {
            return false
        }
        if (extensionSession != null) {
            beginExtensionCloseForTransitionLocked(reopenCamera = false)
        } else if (configuringExtension != null && configuringExtension != ExtensionMode.AUTO) {
            // Let in-flight createExtensionSession finish; onConfigured/onConfigureFailed will reconcile cleanly
            return true
        } else {
            closeSessionsOnlyLocked()
            rebuildStreamsForCurrentConfigLocked()
            configureCaptureSessionLocked(device)
        }
        return true
    }

    private fun rebuildStreamsForCurrentConfigLocked() {
        val st = previewSurfaceTexture ?: return
        val chars = activeCharacteristics
        val cameraId = activeCameraId
        val desiredExt = effectiveSessionExtension()
        val extConstant = mapExtensionConstant(desiredExt)
        val useExtSizes = cameraId != null && extConstant != null && isExtensionSupportedOnCamera(cameraId, extConstant)
        streamsBuiltForExtension = if (useExtSizes) desiredExt else ExtensionMode.AUTO

        val extPreviewSizes = if (useExtSizes) {
            runCatching {
                cameraManager.getCameraExtensionCharacteristics(cameraId)
                    .getExtensionSupportedSizes(extConstant, SurfaceTexture::class.java)
            }.getOrNull()
        } else {
            null
        }
        val extStillSizes = if (useExtSizes) {
            runCatching {
                cameraManager.getCameraExtensionCharacteristics(cameraId)
                    .getExtensionSupportedSizes(extConstant, ImageFormat.JPEG)
            }.getOrNull()
        } else {
            null
        }

        val previewSize = CameraSizeSelector.choosePreviewSize(chars, previewWidth, previewHeight, extPreviewSizes)
        st.setDefaultBufferSize(previewSize.width, previewSize.height)
        val swapped = characteristicsSnapshot.sensorOrientationDegrees == 90 ||
            characteristicsSnapshot.sensorOrientationDegrees == 270
        val uprightW = if (swapped) previewSize.height else previewSize.width
        val uprightH = if (swapped) previewSize.width else previewSize.height
        uprightPreviewWidth = uprightW.coerceAtLeast(1)
        uprightPreviewHeight = uprightH.coerceAtLeast(1)
        onPreviewBufferConfigured?.invoke(uprightW, uprightH, activeLens == LensType.FRONT)
        if (previewSurface == null || previewSurface?.isValid != true) {
            previewSurface?.release()
            previewSurface = Surface(st)
        }

        val captureSize = CameraSizeSelector.chooseStillCaptureSize(chars, extStillSizes)
        val localHandler = threadController.currentHandler
        safeClose { imageReader?.setOnImageAvailableListener(null, null) }
        safeClose { imageReader?.close() }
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
                    captureCoordinator.completePendingJpeg(bytes)
                } catch (e: Throwable) {
                    Timber.w(e, "Failed to read captured JPEG image bytes")
                    captureCoordinator.completePendingJpeg(null)
                } finally {
                    image.close()
                }
            }, localHandler)
        }

        safeClose { rawImageReader?.setOnImageAvailableListener(null, null) }
        safeClose { rawImageReader?.close() }
        rawImageReader = null
        val shouldAttachRaw = organicRawEnabled &&
            _capabilities.value.supportsRawSensor &&
            !isVideoMode &&
            activeLens != LensType.FRONT &&
            desiredExt == ExtensionMode.AUTO
        if (shouldAttachRaw) {
            val rawSize = CameraSizeSelector.chooseRawCaptureSize(chars)
            if (rawSize != null) {
                rawImageReader = ImageReader.newInstance(
                    rawSize.width,
                    rawSize.height,
                    ImageFormat.RAW_SENSOR,
                    MAX_RAW_IMAGES
                )
            }
        }
    }

    private fun configureCaptureSessionLocked(camera: CameraDevice) {
        closeSessionsOnlyLocked()
        val prevSurface = previewSurface ?: return
        val stillSurface = imageReader?.surface ?: return
        val localExecutor = threadController.currentExecutor ?: return
        val currentSessionGen = ++sessionGeneration

        val desiredExt = effectiveSessionExtension()
        val extensionConstant = mapExtensionConstant(desiredExt)
        val canUseExtension = extensionConstant != null &&
            isExtensionSupportedOnCamera(camera.id, extensionConstant)

        val targetExtension = if (canUseExtension) desiredExt else ExtensionMode.AUTO
        configuringExtension = targetExtension

        if (canUseExtension) {
            val supportedExtKeys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching {
                    cameraManager.getCameraExtensionCharacteristics(camera.id)
                        .getAvailableCaptureRequestKeys(extensionConstant)
                }.getOrNull()
            } else {
                null
            }
            val outputs = listOf(OutputConfiguration(prevSurface), OutputConfiguration(stillSurface))
            val extConfig = ExtensionSessionConfiguration(
                extensionConstant,
                outputs,
                localExecutor,
                object : CameraExtensionSession.StateCallback() {
                    override fun onConfigured(session: CameraExtensionSession) {
                        if (!isSurfaceAttached || cameraDevice !== camera || currentSessionGen != sessionGeneration) {
                            safeClose { session.close() }
                            return
                        }
                        configuringExtension = null
                        extensionSession = session
                        activeExtensionKeys = supportedExtKeys
                        activeExtension = targetExtension
                        lastAppliedRequestConfig = null
                        if (effectiveSessionExtension() != targetExtension) {
                            // User switched preset or enabled flash while initSession was in flight
                            beginExtensionCloseForTransitionLocked(reopenCamera = false)
                        } else {
                            updateRepeatingRequestLocked(force = true)
                            onSessionActive?.invoke()
                        }
                    }

                    override fun onConfigureFailed(session: CameraExtensionSession) {
                        if (isSurfaceAttached && cameraDevice === camera && currentSessionGen == sessionGeneration) {
                            configuringExtension = null
                            fallbackToStandardAfterExtensionFailureLocked(camera, targetExtension, localExecutor)
                        }
                    }

                    override fun onClosed(session: CameraExtensionSession) {
                        if (extensionSession === session) {
                            extensionSession = null
                            activeExtensionKeys = null
                            lastAppliedRequestConfig = null
                        }
                        if (isClosingExtensionSession && (closingExtensionSession == null || closingExtensionSession === session)) {
                            onExtensionSessionClosedLocked()
                        }
                    }
                }
            )
            runCatching { camera.createExtensionSession(extConfig) }
                .onFailure {
                    configuringExtension = null
                    fallbackToStandardAfterExtensionFailureLocked(camera, targetExtension, localExecutor)
                }
        } else {
            configureStandardSessionLocked(camera, prevSurface, stillSurface, localExecutor, currentSessionGen)
        }
    }

    private fun fallbackToStandardAfterExtensionFailureLocked(
        camera: CameraDevice,
        failed: ExtensionMode,
        executor: Executor
    ) {
        // Record the failed Extension so standard session onConfigured() does not re-enter
        // createExtensionSession in an infinite loop, and rebuild standard-compliant streams.
        failedExtension = failed
        if (streamsBuiltForExtension != ExtensionMode.AUTO) {
            rebuildStreamsForCurrentConfigLocked()
        }
        val prevSurface = previewSurface ?: return
        val stillSurface = imageReader?.surface ?: return
        val fallbackGen = ++sessionGeneration
        configureStandardSessionLocked(camera, prevSurface, stillSurface, executor, fallbackGen)
    }

    private fun configureStandardSessionLocked(
        camera: CameraDevice,
        prevSurface: Surface,
        stillSurface: Surface,
        executor: Executor,
        expectedSessionGen: Long
    ) {
        configuringExtension = ExtensionMode.AUTO
        val rawSurface = rawImageReader?.surface
        val outputs = buildList {
            add(OutputConfiguration(prevSurface))
            add(OutputConfiguration(stillSurface))
            if (rawSurface != null) add(OutputConfiguration(rawSurface))
        }
        val sessionConfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            outputs,
            executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (!isSurfaceAttached || cameraDevice !== camera || expectedSessionGen != sessionGeneration) {
                        safeClose { session.close() }
                        return
                    }
                    configuringExtension = null
                    captureSession = session
                    activeExtensionKeys = null
                    activeExtension = ExtensionMode.AUTO
                    lastAppliedRequestConfig = null
                    val desiredNow = effectiveSessionExtension()
                    if (desiredNow != ExtensionMode.AUTO &&
                        mapExtensionConstant(desiredNow)?.let { isExtensionSupportedOnCamera(camera.id, it) } == true
                    ) {
                        closeSessionsOnlyLocked()
                        rebuildStreamsForCurrentConfigLocked()
                        configureCaptureSessionLocked(camera)
                    } else {
                        updateRepeatingRequestLocked(force = true)
                        onSessionActive?.invoke()
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    if (expectedSessionGen == sessionGeneration) {
                        configuringExtension = null
                        _sessionState.value = CameraSessionState.Error("Failed to configure Camera2 session.")
                    }
                }
            }
        )
        runCatching { camera.createCaptureSession(sessionConfig) }
            .onFailure { err ->
                configuringExtension = null
                _sessionState.value = CameraSessionState.Error(err.message ?: "Session creation error.")
            }
    }

    private fun updateRepeatingRequestLocked(force: Boolean = false) {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        if (!isSurfaceAttached || isClosingExtensionSession) return
        val extSession = extensionSession
        val stdSession = captureSession
        if (extSession == null && stdSession == null) return
        val localExecutor = threadController.currentExecutor ?: return
        val localHandler = threadController.currentHandler ?: return
        val config = effectiveRequestConfigForSession(isExtension = extSession != null)

        if (!force && config == lastAppliedRequestConfig) {
            return
        }

        if (extSession != null && !force) {
            val nowMs = SystemClock.elapsedRealtime()
            val elapsedMs = nowMs - lastExtRepeatingMs
            if (elapsedMs < EXT_REPEATING_MIN_INTERVAL_MS) {
                localHandler.removeCallbacks(deferredExtRepeatingRunnable)
                localHandler.postDelayed(
                    deferredExtRepeatingRunnable,
                    (EXT_REPEATING_MIN_INTERVAL_MS - elapsedMs).coerceAtLeast(16L)
                )
                return
            }
        }
        localHandler.removeCallbacks(deferredExtRepeatingRunnable)

        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, config)
            }
            if (extSession != null) {
                extSession.setRepeatingRequest(
                    builder.build(),
                    localExecutor,
                    object : CameraExtensionSession.ExtensionCaptureCallback() {
                        override fun onCaptureResultAvailable(
                            session: CameraExtensionSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val nowMs = SystemClock.elapsedRealtime()
                                val polledFaces = afMeteringController.pollFacesIfDueLocked(result, nowMs)
                                metricsExtractor.extractIfDue(
                                    result = result,
                                    sensorActiveArray = characteristicsSnapshot.sensorActiveArray,
                                    activeLens = activeLens,
                                    nowMs = nowMs,
                                    preExtractedFaces = afMeteringController.cachedFaces,
                                    hasPreExtractedFaces = true
                                )?.let { metrics ->
                                    _sceneMetrics.value = metrics
                                }
                                if (polledFaces != null) {
                                    afMeteringController.evaluateFaceMeteringLocked(polledFaces, nowMs)
                                }
                            }
                        }
                    }
                )
                lastExtRepeatingMs = SystemClock.elapsedRealtime()
            } else if (stdSession != null) {
                stdSession.setRepeatingRequest(
                    builder.build(),
                    previewCaptureCallback,
                    localHandler
                )
            }
            lastAppliedRequestConfig = config
            _sessionState.value = CameraSessionState.Active(
                activeLens = activeLens,
                activeExtension = activeExtension,
                zoomRatio = config.zoomRatio
            )
        } catch (err: CameraAccessException) {
            Timber.w(err, "CameraAccessException starting repeating request")
            _sessionState.value = CameraSessionState.Error(err.message ?: "Camera access error.")
        } catch (e: Exception) {
            Timber.d(e, "Session closed mid-reconfigure; next openOrReconfigureLocked recovers")
        }
    }

    private fun currentRequestConfig(): RequestConfigSnapshot {
        val resolvedZoom = if (activeLens == LensType.FRONT) {
            1.0f
        } else {
            customZoomRatio ?: LensSelectionPolicy.resolveZoomRatio(activeLens, _capabilities.value)
        }
        val chars = characteristicsSnapshot
        return RequestConfigSnapshot(
            zoomRatio = resolvedZoom,
            exposureOffset = exposureOffset.coerceIn(chars.evRange.first, chars.evRange.last),
            supportsOis = chars.supportsOis,
            supportsVideoStabilization = chars.supportsVideoStabilization,
            supportsPreviewStabilization = chars.supportsPreviewStabilization,
            isVideoMode = isVideoMode,
            videoStabilizationEnabled = videoStabilizationEnabled,
            hasFlashUnit = chars.hasFlashUnit,
            supportsEdgeOff = chars.supportsEdgeOff,
            supportsContinuousVideoAf = chars.supportsContinuousVideoAf,
            supportsAutoAf = chars.supportsAutoAf,
            tapAfLockActive = afMeteringController.isTapAfActive,
            aeLockEnabled = afMeteringController.isAeAfLocked &&
                !afMeteringController.isAeLockSuspendedForEvDrag &&
                chars.supportsAeLock,
            reduceEdgeSharpening = reduceEdgeSharpening,
            maxAfRegions = chars.maxAfRegions,
            maxAeRegions = chars.maxAeRegions,
            isoRange = chars.isoRange,
            shutterRangeNanos = chars.shutterRange,
            maxFocusDiopters = chars.maxFocusDiopters,
            fallbackManualIso = lastMeteredIso,
            fallbackManualShutterNanos = lastMeteredExposureNanos,
            flashMode = flashMode,
            proOverrides = proOverrides,
            afRegion = if (chars.maxAfRegions > 0) afMeteringController.pendingAfRegion else null,
            faceMeteringRegion = if (chars.maxAeRegions > 0) afMeteringController.activeFaceMeteringRegion else null,
            jpegOrientationDegrees = AspectRatioCropMath.computeJpegOrientation(
                sensorOrientationDegrees = chars.sensorOrientationDegrees,
                deviceRotationDegrees = deviceRotationDegrees,
                isFrontFacing = activeLens == LensType.FRONT
            ),
            supportedFaceDetectMode = chars.faceDetectMode,
            targetFpsRange = FpsRangeSelector.select(chars.fpsRanges, targetVideoFps),
            supportedKeys = activeExtensionKeys
        )
    }

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureProgressed(
            session: CameraCaptureSession,
            request: CaptureRequest,
            partialResult: CaptureResult
        ) {
            captureCoordinator.processAePrecaptureResult(partialResult, isTotalResult = false)
        }

        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            captureCoordinator.processAePrecaptureResult(result, isTotalResult = true)
            if (!proOverrides.enabled || (proOverrides.iso == null && proOverrides.shutterTimeNanos == null)) {
                result.get(CaptureResult.SENSOR_SENSITIVITY)?.takeIf { it > 0 }?.let {
                    lastMeteredIso = it
                }
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.takeIf { it > 0L }?.let {
                    lastMeteredExposureNanos = it
                }
            }
            val nowMs = SystemClock.elapsedRealtime()
            val polledFaces = afMeteringController.pollFacesIfDueLocked(result, nowMs)
            metricsExtractor.extractIfDue(
                result = result,
                sensorActiveArray = characteristicsSnapshot.sensorActiveArray,
                activeLens = activeLens,
                nowMs = nowMs,
                preExtractedFaces = afMeteringController.cachedFaces,
                hasPreExtractedFaces = true
            )?.let { metrics ->
                _sceneMetrics.value = metrics
            }
            if (polledFaces != null) {
                afMeteringController.evaluateFaceMeteringLocked(polledFaces, nowMs)
            }
        }
    }

    private fun effectiveRequestConfigForSession(isExtension: Boolean): RequestConfigSnapshot {
        val raw = currentRequestConfig()
        if (!isExtension) return raw
        val allowed = raw.supportedKeys ?: return raw
        return raw.copy(
            zoomRatio = if (CaptureRequest.CONTROL_ZOOM_RATIO in allowed) raw.zoomRatio else 1.0f,
            exposureOffset = if (CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION in allowed) raw.exposureOffset else 0,
            reduceEdgeSharpening = if (CaptureRequest.EDGE_MODE in allowed) raw.reduceEdgeSharpening else false,
            flashMode = if (CaptureRequest.CONTROL_AE_MODE in allowed) raw.flashMode else FlashMode.OFF,
            proOverrides = if (CaptureRequest.COLOR_CORRECTION_GAINS in allowed) {
                raw.proOverrides.copy(iso = null, shutterTimeNanos = null, manualFocusDiopters = null)
            } else {
                ProOverrides()
            },
            afRegion = if (CaptureRequest.CONTROL_AF_REGIONS in allowed) raw.afRegion else null,
            faceMeteringRegion = if (CaptureRequest.CONTROL_AE_REGIONS in allowed) raw.faceMeteringRegion else null,
            targetFpsRange = if (CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE in allowed) raw.targetFpsRange else null
        )
    }

    private fun beginExtensionCloseForTransitionLocked(reopenCamera: Boolean) {
        val oldExt = extensionSession
        val handler = threadController.currentHandler
        handler?.removeCallbacks(deferredExtRepeatingRunnable)
        pendingReconfigureAfterClose = true
        pendingCameraReopenAfterClose = pendingCameraReopenAfterClose || reopenCamera
        configuringExtension = null
        lastAppliedRequestConfig = null

        if (oldExt != null) {
            isClosingExtensionSession = true
            closingExtensionSession = oldExt
            extensionSession = null
            activeExtensionKeys = null
            sessionGeneration++
            safeClose { oldExt.stopRepeating() }
            safeClose { oldExt.close() }
            handler?.removeCallbacks(extCloseWatchdogRunnable)
            handler?.postDelayed(extCloseWatchdogRunnable, EXT_CLOSE_WATCHDOG_MS)
        } else if (!isClosingExtensionSession) {
            onExtensionSessionClosedLocked()
        }
    }

    private fun onExtensionSessionClosedLocked() {
        val handler = threadController.currentHandler
        handler?.removeCallbacks(extCloseWatchdogRunnable)
        isClosingExtensionSession = false
        closingExtensionSession = null
        val needReopen = pendingCameraReopenAfterClose
        val needReconfig = pendingReconfigureAfterClose
        pendingCameraReopenAfterClose = false
        pendingReconfigureAfterClose = false

        if (!isSurfaceAttached) return
        if (needReopen) {
            openOrReconfigureLocked(forceSurfaceRebuild = true)
        } else if (needReconfig) {
            val device = cameraDevice ?: return
            closeSessionsOnlyLocked()
            rebuildStreamsForCurrentConfigLocked()
            configureCaptureSessionLocked(device)
        }
    }

    private fun closeSessionsOnlyLocked() {
        val handler = threadController.currentHandler
        handler?.removeCallbacks(deferredExtRepeatingRunnable)
        handler?.removeCallbacks(extCloseWatchdogRunnable)
        isClosingExtensionSession = false
        closingExtensionSession = null
        pendingReconfigureAfterClose = false
        pendingCameraReopenAfterClose = false
        configuringExtension = null
        lastAppliedRequestConfig = null
        safeClose { extensionSession?.stopRepeating() }
        safeClose { extensionSession?.close() }
        extensionSession = null
        activeExtensionKeys = null
        safeClose { captureSession?.stopRepeating() }
        safeClose { captureSession?.abortCaptures() }
        safeClose { captureSession?.close() }
        captureSession = null
    }

    private fun closeSessionAndDeviceLocked() {
        captureCoordinator.cancelPendingCaptures()
        closeSessionsOnlyLocked()
        safeClose { cameraDevice?.close() }
        cameraDevice = null
        safeClose { imageReader?.setOnImageAvailableListener(null, null) }
        safeClose { imageReader?.close() }
        imageReader = null
        safeClose { rawImageReader?.setOnImageAvailableListener(null, null) }
        safeClose { rawImageReader?.close() }
        rawImageReader = null
        activeCameraId = null
        activeCharacteristics = null
    }

    private inline fun safeClose(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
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
        private const val EXT_CLOSE_WATCHDOG_MS = 650L
        private const val EXT_REPEATING_MIN_INTERVAL_MS = 70L
        private const val MAX_STILL_IMAGES = 2
        private const val MAX_RAW_IMAGES = 6
    }
}
