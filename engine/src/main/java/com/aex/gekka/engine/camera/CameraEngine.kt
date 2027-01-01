package com.aex.gekka.engine.camera

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.Face
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Range
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.camera.FaceMeteringTracker
import com.aex.gekka.domain.camera.FaceMeteringUpdate
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.camera.SensorRegion
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.SceneMetrics
import timber.log.Timber
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.engine.shader.OrganicRawGpuProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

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
    private val threadLock = Any()
    private val captureMutex = Mutex()

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraExecutor: Executor? = null
    private var activeSessionOwnerToken: Long = 0L
    private var threadEpoch: Long = 0L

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
    private val organicGpuProcessor = OrganicRawGpuProcessor()
    private var previewSurface: Surface? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewWidth: Int = 1440
    private var previewHeight: Int = 1080
    private var uprightPreviewWidth: Int = 1080
    private var uprightPreviewHeight: Int = 1440
    private var activeCameraId: String? = null
    private var activeCharacteristics: CameraCharacteristics? = null
    private var sensorActiveArray: Rect? = null
    private var sensorOrientationDegrees: Int = 90
    private var activeSupportsOis: Boolean = false
    private var activeSupportsVideoStabilization: Boolean = false
    private var activeSupportsPreviewStabilization: Boolean = false
    private var activeSupportsEdgeOff: Boolean = true
    private var activeSupportsContinuousVideoAf: Boolean = false
    private var activeSupportsAutoAf: Boolean = true
    @Volatile
    private var activeSupportsAeLock: Boolean = true
    private var activeMaxAfRegions: Int = 1
    private var activeMaxAeRegions: Int = 1
    private var activeEvRange: IntRange = -2..2
    private var activeIsoRange: IntRange = 50..3200
    private var activeShutterRange: LongRange = 250_000L..1_000_000_000L
    private var activeMaxFocusDiopters: Float = 10.0f
    private var activeHasFlashUnit: Boolean = false
    private var activeFaceDetectMode: Int = CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
    private var lastFacePollMs: Long = 0L
    private var cachedFaces: Array<Face>? = null
    private var activeFpsRanges: List<Range<Int>> = emptyList()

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
    private var pendingAfRegion: MeteringRectangle? = null
    private var activeFaceMeteringRegion: MeteringRectangle? = null
    private var isTapAfActive: Boolean = false
    @Volatile
    private var isAeAfLocked: Boolean = false
    @Volatile
    private var isAeLockSuspendedForEvDrag: Boolean = false
    private var lastMeteredIso: Int = CaptureRequestConfigurator.FALLBACK_MANUAL_ISO
    private var lastMeteredExposureNanos: Long = CaptureRequestConfigurator.FALLBACK_MANUAL_SHUTTER_NANOS

    private val afResetRunnable = Runnable {
        if (!isAeAfLocked && (pendingAfRegion != null || isTapAfActive)) {
            pendingAfRegion = null
            isTapAfActive = false
            faceMeteringTracker.reset()
            cancelAfLockLocked()
            updateRepeatingRequestLocked()
        }
    }

    private val aeRelockRunnable = Runnable {
        if (isAeAfLocked && isAeLockSuspendedForEvDrag) {
            isAeLockSuspendedForEvDrag = false
            updateRepeatingRequestLocked()
        }
    }

    private val metricsExtractor = SceneMetricsExtractor()
    private val aePrecaptureTracker = AePrecaptureTracker()
    private val faceMeteringTracker = FaceMeteringTracker()

    @Volatile
    private var pendingCapture: CompletableDeferred<ByteArray?>? = null
    @Volatile
    private var pendingAePrecapture: CompletableDeferred<Unit>? = null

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
        postToCamera {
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
        postIfAlive {
            if (expectedTexture != null && previewSurfaceTexture !== expectedTexture) {
                return@postIfAlive
            }
            isSurfaceAttached = false
            openGeneration++
            sessionGeneration++
            isTapAfActive = false
            pendingAfRegion = null
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            cancelPendingAfResetLocked()
            closeSessionAndDeviceLocked()
            previewSurface?.release()
            previewSurface = null
            previewSurfaceTexture = null
            _sessionState.value = CameraSessionState.Idle
        }
    }

    override fun setLens(lens: LensType) {
        postToCamera {
            val previousLens = activeLens
            val resolved = LensSelectionPolicy.resolveLens(lens, previousLens, _capabilities.value)
            val wasFront = previousLens == LensType.FRONT
            val isNowFront = resolved == LensType.FRONT
            activeLens = resolved
            customZoomRatio = null
            pendingAfRegion = null
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            isTapAfActive = false
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            cancelPendingAfResetLocked()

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
                cancelAfLockLocked()
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setZoomRatio(zoomRatio: Float) {
        if (!zoomRatio.isFinite()) return
        postIfAlive {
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
        postToCamera {
            val resolved = LensSelectionPolicy.resolveExtension(mode, _capabilities.value)
            requestedExtension = resolved
            failedExtension = null
            reconcileSessionExtensionLocked()
        }
    }

    override fun setExposureOffset(evSteps: Int) {
        if (exposureOffset == evSteps) return
        exposureOffset = evSteps
        postIfAlive {
            updateRepeatingRequestLocked()
        }
    }

    override fun setReduceEdgeSharpening(enabled: Boolean) {
        if (reduceEdgeSharpening == enabled) return
        reduceEdgeSharpening = enabled
        postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setFlashMode(mode: FlashMode) {
        postToCamera {
            if (flashMode == mode) return@postToCamera
            flashMode = mode
            if (!isSurfaceAttached || cameraDevice == null) return@postToCamera
            // Samsung Camera2 Extensions (Night/HDR/Bokeh) do not perform 2-stage AE flash
            // precapture metering and blow out highlights; seamlessly switch to standard Camera2
            // when flash is AUTO/ON, and restore the preset's Extension when flash returns to OFF.
            if (!reconcileSessionExtensionLocked()) {
                updateRepeatingRequestLocked()
            }
        }
    }

    override fun setProOverrides(overrides: ProOverrides) {
        postToCamera {
            if (proOverrides == overrides) return@postToCamera
            proOverrides = overrides
            if (overrides.enabled && (
                    overrides.manualFocusDiopters != null ||
                        overrides.iso != null ||
                        overrides.shutterTimeNanos != null
                    )
            ) {
                activeFaceMeteringRegion = null
                faceMeteringTracker.reset()
                isAeAfLocked = false
                isAeLockSuspendedForEvDrag = false
                cancelPendingAfResetLocked()
            }
            if (overrides.enabled && overrides.manualFocusDiopters != null) {
                isTapAfActive = false
                pendingAfRegion = null
                cancelPendingAfResetLocked()
            }
            if (!isSurfaceAttached || cameraDevice == null) return@postToCamera
            // Camera2 Extensions strip manual ISO/shutter/MF overrides; seamlessly bypass to
            // standard Camera2 while manual Pro controls are active and restore when Auto.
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
        postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setVideoMode(enabled: Boolean) {
        if (isVideoMode == enabled) return
        isVideoMode = enabled
        postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setVideoStabilizationEnabled(enabled: Boolean) {
        if (videoStabilizationEnabled == enabled) return
        videoStabilizationEnabled = enabled
        postIfAlive { updateRepeatingRequestLocked() }
    }

    override fun setOrganicRawEnabled(enabled: Boolean) {
        postIfAlive {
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
        postIfAlive {
            if (activeMaxAfRegions <= 0) return@postIfAlive
            if (proOverrides.enabled && proOverrides.manualFocusDiopters != null) return@postIfAlive
            val array = sensorActiveArray ?: return@postIfAlive
            val clampedX = normalizedX.coerceIn(0f, 1f)
            val clampedY = normalizedY.coerceIn(0f, 1f)
            val (mappedX, mappedY) = if (viewportWidth > 0 && viewportHeight > 0) {
                val crop = AspectRatioCropMath.computeCenterCropScale(
                    sourceWidth = uprightPreviewWidth,
                    sourceHeight = uprightPreviewHeight,
                    targetWidth = viewportWidth,
                    targetHeight = viewportHeight
                )
                (0.5f + (clampedX - 0.5f) * crop.scaleU).coerceIn(0f, 1f) to
                    (0.5f + (clampedY - 0.5f) * crop.scaleV).coerceIn(0f, 1f)
            } else {
                clampedX to clampedY
            }
            pendingAfRegion = CaptureRequestConfigurator.buildMeteringRectangle(
                sensorActiveArray = array,
                normalizedX = mappedX,
                normalizedY = mappedY,
                sensorOrientationDegrees = sensorOrientationDegrees,
                isFrontFacing = activeLens == LensType.FRONT
            )
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            cancelPendingAfResetLocked()
            val canTriggerAf = captureSession != null ||
                (extensionSession != null && activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true)
            isTapAfActive = canTriggerAf
            updateRepeatingRequestLocked()
            if (canTriggerAf) {
                triggerSingleAfLockLocked()
            }
            scheduleAfResetLocked()
        }
    }

    override fun canLockAeAf(): Boolean {
        if (!activeSupportsAeLock) return false
        if (hasManualProOverrides()) return false
        val ext = extensionSession
        if (ext != null) {
            val keys = activeExtensionKeys ?: return false
            return CaptureRequest.CONTROL_AE_LOCK in keys
        }
        return captureSession != null
    }

    override fun lockAeAf(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        postIfAlive {
            if (!canLockAeAf()) return@postIfAlive
            val array = sensorActiveArray ?: return@postIfAlive
            val clampedX = normalizedX.coerceIn(0f, 1f)
            val clampedY = normalizedY.coerceIn(0f, 1f)
            val (mappedX, mappedY) = if (viewportWidth > 0 && viewportHeight > 0) {
                val crop = AspectRatioCropMath.computeCenterCropScale(
                    sourceWidth = uprightPreviewWidth,
                    sourceHeight = uprightPreviewHeight,
                    targetWidth = viewportWidth,
                    targetHeight = viewportHeight
                )
                (0.5f + (clampedX - 0.5f) * crop.scaleU).coerceIn(0f, 1f) to
                    (0.5f + (clampedY - 0.5f) * crop.scaleV).coerceIn(0f, 1f)
            } else {
                clampedX to clampedY
            }
            pendingAfRegion = CaptureRequestConfigurator.buildMeteringRectangle(
                sensorActiveArray = array,
                normalizedX = mappedX,
                normalizedY = mappedY,
                sensorOrientationDegrees = sensorOrientationDegrees,
                isFrontFacing = activeLens == LensType.FRONT
            )
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            cancelPendingAfResetLocked()
            val canTriggerAf = captureSession != null ||
                (extensionSession != null && activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true)
            isTapAfActive = canTriggerAf
            isAeAfLocked = true
            isAeLockSuspendedForEvDrag = false
            updateRepeatingRequestLocked()
            if (canTriggerAf) {
                triggerSingleAfLockLocked()
            }
        }
    }

    override fun unlockAeAf() {
        postIfAlive {
            if (!isAeAfLocked && !isTapAfActive && pendingAfRegion == null) return@postIfAlive
            cancelPendingAfResetLocked()
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            isTapAfActive = false
            pendingAfRegion = null
            faceMeteringTracker.reset()
            cancelAfLockLocked()
            updateRepeatingRequestLocked()
        }
    }

    override fun setAeLockSuspendedForEvDrag(suspended: Boolean) {
        postIfAlive {
            if (!isAeAfLocked) return@postIfAlive
            val handler = synchronized(threadLock) { cameraHandler }
            handler?.removeCallbacks(aeRelockRunnable)
            if (suspended) {
                if (!isAeLockSuspendedForEvDrag) {
                    isAeLockSuspendedForEvDrag = true
                    updateRepeatingRequestLocked()
                }
            } else {
                if (handler != null) {
                    handler.postDelayed(aeRelockRunnable, AE_RELOCK_SETTLE_DELAY_MS)
                } else {
                    isAeLockSuspendedForEvDrag = false
                    updateRepeatingRequestLocked()
                }
            }
        }
    }

    override suspend fun captureJpegBytes(): ByteArray? = captureMutex.withLock {
        val ranPrecapture = runAePrecaptureIfNeeded()
        val deferred = CompletableDeferred<ByteArray?>()
        pendingCapture = deferred

        val posted = postIfAlive {
            val device = cameraDevice
            val readerSurface = imageReader?.surface
            val localHandler = cameraHandler
            val localExecutor = cameraExecutor
            if (device == null || readerSurface == null || !isSurfaceAttached || localHandler == null || localExecutor == null) {
                deferred.complete(null)
                return@postIfAlive
            }

            // Drain any stale timed-out JPEG still sitting in ImageReader before issuing this shot
            try {
                while (true) {
                    val stale = imageReader?.acquireNextImage() ?: break
                    stale.close()
                }
            } catch (e: Exception) {
                Timber.d(e, "Best-effort stale frame drain")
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

        val timeoutMs = if (activeExtension == ExtensionMode.NIGHT) NIGHT_CAPTURE_TIMEOUT_MS else CAPTURE_TIMEOUT_MS
        try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            if (pendingCapture === deferred) pendingCapture = null
            if (ranPrecapture) {
                postIfAlive {
                    if (isAeAfLocked && isAeLockSuspendedForEvDrag) {
                        isAeLockSuspendedForEvDrag = false
                    }
                    cancelAePrecaptureLocked()
                }
            }
        }
    }

    override suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? = captureMutex.withLock {
        val count = frameCount.coerceIn(1, MAX_ORGANIC_RAW_FRAMES)
        val rawDeferred = CompletableDeferred<List<CapturedRawFrame>?>()
        val config = currentRequestConfig()
        val activeZoom = config.zoomRatio
        val activeLensSnapshot = activeLens
        val jpegOrientation = config.jpegOrientationDegrees

        val posted = postIfAlive {
            val device = cameraDevice
            val rawReader = rawImageReader
            val rawSurface = rawReader?.surface
            val stdSession = captureSession
            val localHandler = cameraHandler
            if (device == null || rawReader == null || rawSurface == null || stdSession == null || !isSurfaceAttached || localHandler == null) {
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
                                cameraManager, activeCharacteristics, res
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

        val frames = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { rawDeferred.await() }
        if (frames.isNullOrEmpty()) return@withLock null
        withContext(defaultDispatcher) {
            OrganicRawCaptureHelper.developOrganicFrames(
                cameraManager = cameraManager,
                logicalChars = activeCharacteristics,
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
        val posted = postIfAlive {
            val device = cameraDevice
            val prevSurface = previewSurface
            val stdSession = captureSession
            val localHandler = cameraHandler
            val manualExposure = proOverrides.enabled &&
                (proOverrides.iso != null || proOverrides.shutterTimeNanos != null)
            val needsPrecapture = stdSession != null &&
                extensionSession == null &&
                device != null &&
                prevSurface != null &&
                localHandler != null &&
                isSurfaceAttached &&
                activeHasFlashUnit &&
                !manualExposure &&
                (flashMode == FlashMode.ON || flashMode == FlashMode.AUTO)

            if (!needsPrecapture) {
                precapture.complete(Unit)
                return@postIfAlive
            }

            triggered.set(true)
            aePrecaptureTracker.reset()
            pendingAePrecapture = precapture
            if (isAeAfLocked && !isAeLockSuspendedForEvDrag) {
                isAeLockSuspendedForEvDrag = true
                updateRepeatingRequestLocked()
            }
            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(prevSurface)
                    CaptureRequestConfigurator.applyPreviewParams(
                        this,
                        currentRequestConfig().copy(aeLockEnabled = false)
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
            withTimeoutOrNull(AE_PRECAPTURE_TIMEOUT_MS) { precapture.await() }
        } finally {
            if (pendingAePrecapture === precapture) {
                pendingAePrecapture = null
            }
            postIfAlive {
                aePrecaptureTracker.reset()
            }
        }
        return triggered.get()
    }

    private fun cancelAePrecaptureLocked() {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        val stdSession = captureSession ?: return
        val localHandler = synchronized(threadLock) { cameraHandler } ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, currentRequestConfig())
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

    override fun acquireSessionToken(): Long = synchronized(threadLock) {
        ++activeSessionOwnerToken
    }

    override fun releaseSession(token: Long) {
        val isCurrentOwner = synchronized(threadLock) {
            token == activeSessionOwnerToken
        }
        if (isCurrentOwner) {
            release()
        }
    }

    override fun release() {
        val oldThread: HandlerThread?
        val oldHandler: Handler?
        val releaseEpoch: Long
        synchronized(threadLock) {
            releaseEpoch = ++threadEpoch
            oldThread = cameraThread
            oldHandler = cameraHandler
            cameraThread = null
            cameraHandler = null
            cameraExecutor = null
        }
        oldHandler?.post {
            val stillCurrentEpoch = synchronized(threadLock) { threadEpoch == releaseEpoch }
            if (!stillCurrentEpoch) return@post
            isSurfaceAttached = false
            openGeneration++
            sessionGeneration++
            isTapAfActive = false
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            isVideoMode = false
            cancelPendingAfResetLocked()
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
            pendingAfRegion = null
            aePrecaptureTracker.reset()
            _sessionState.value = CameraSessionState.Idle
        }
        oldThread?.quitSafely()
    }

    private fun postToCamera(block: () -> Unit) {
        val handler = synchronized(threadLock) {
            if (cameraThread == null || cameraHandler == null) {
                ++threadEpoch
                val thread = HandlerThread(CAMERA_THREAD_NAME).apply { start() }
                val h = Handler(thread.looper)
                cameraThread = thread
                cameraHandler = h
                cameraExecutor = Executor { runnable -> h.post(runnable) }
            }
            cameraHandler
        }
        handler?.post(block)
    }

    private fun postIfAlive(block: () -> Unit): Boolean {
        val handler = synchronized(threadLock) { cameraHandler } ?: return false
        return handler.post(block)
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
        hydrateActiveCameraCharacteristicsLocked(chars)
        rebuildStreamsForCurrentConfigLocked()

        val localHandler = synchronized(threadLock) { cameraHandler } ?: return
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

    private fun hydrateActiveCameraCharacteristicsLocked(chars: CameraCharacteristics?) {
        sensorActiveArray = chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        sensorOrientationDegrees = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        activeMaxAfRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0
        activeMaxAeRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0
        val oisModes = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        activeSupportsOis = oisModes?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val videoStabModes = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        activeSupportsVideoStabilization = videoStabModes?.contains(
            CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON
        ) == true
        activeSupportsPreviewStabilization = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            videoStabModes?.contains(
                CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
            ) == true
        val edgeModes = chars?.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
        activeSupportsEdgeOff = edgeModes?.contains(CameraCharacteristics.EDGE_MODE_OFF) != false
        val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        activeSupportsContinuousVideoAf = afModes?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true
        activeSupportsAutoAf = afModes == null || afModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO)
        activeSupportsAeLock = chars?.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) != false
        val evRaw = chars?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        activeEvRange = if (evRaw != null) evRaw.lower..evRaw.upper else -2..2
        val isoRaw = chars?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        activeIsoRange = if (isoRaw != null) isoRaw.lower..isoRaw.upper else 50..3200
        val shutterRaw = chars?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        activeShutterRange = if (shutterRaw != null) {
            shutterRaw.lower.coerceAtLeast(100_000L)..shutterRaw.upper.coerceAtMost(4_000_000_000L)
        } else {
            250_000L..1_000_000_000L
        }
        activeMaxFocusDiopters = (chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10.0f)
            .coerceAtLeast(1.0f)
        activeHasFlashUnit = chars?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val maxFaceCount = chars?.get(CameraCharacteristics.STATISTICS_INFO_MAX_FACE_COUNT) ?: 0
        val faceModes = chars?.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
        activeFaceDetectMode = when {
            maxFaceCount <= 0 || faceModes == null -> CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE in faceModes ->
                CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL in faceModes ->
                CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL
            else -> CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
        }
        lastFacePollMs = 0L
        cachedFaces = null
        activeFpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty()
        pendingAfRegion = null
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
        isTapAfActive = false
        isAeAfLocked = false
        isAeLockSuspendedForEvDrag = false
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
        val swapped = sensorOrientationDegrees == 90 || sensorOrientationDegrees == 270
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
        val localHandler = synchronized(threadLock) { cameraHandler }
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
                    pendingCapture?.complete(bytes)
                } catch (e: Throwable) {
                    Timber.w(e, "Failed to read captured JPEG image bytes")
                    pendingCapture?.complete(null)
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
        val localExecutor = synchronized(threadLock) { cameraExecutor } ?: return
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
        val localExecutor = synchronized(threadLock) { cameraExecutor } ?: return
        val localHandler = synchronized(threadLock) { cameraHandler } ?: return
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
                                val polledFaces = pollFacesIfDueLocked(result, nowMs)
                                metricsExtractor.extractIfDue(
                                    result = result,
                                    sensorActiveArray = sensorActiveArray,
                                    activeLens = activeLens,
                                    nowMs = nowMs,
                                    preExtractedFaces = cachedFaces,
                                    hasPreExtractedFaces = true
                                )?.let { metrics ->
                                    _sceneMetrics.value = metrics
                                }
                                if (polledFaces != null) {
                                    evaluateFaceMeteringLocked(polledFaces, nowMs)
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

    private fun triggerSingleAfLockLocked() {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        val stdSession = captureSession
        val extSession = extensionSession
        val localHandler = synchronized(threadLock) { cameraHandler } ?: return
        val localExecutor = synchronized(threadLock) { cameraExecutor }
        try {
            val afBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, currentRequestConfig())
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
            }
            if (stdSession != null) {
                stdSession.capture(afBuilder.build(), null, localHandler)
            } else if (extSession != null &&
                localExecutor != null &&
                activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true
            ) {
                extSession.capture(afBuilder.build(), localExecutor, object : CameraExtensionSession.ExtensionCaptureCallback() {})
            }
        } catch (e: Exception) {
            Timber.d(e, "Transient AF trigger failure during lens/session switch")
        }
    }

    private fun cancelAfLockLocked() {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        val stdSession = captureSession
        val extSession = extensionSession
        val localHandler = synchronized(threadLock) { cameraHandler } ?: return
        val localExecutor = synchronized(threadLock) { cameraExecutor }
        try {
            val cancelBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, currentRequestConfig())
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL)
            }
            if (stdSession != null) {
                stdSession.capture(cancelBuilder.build(), null, localHandler)
            } else if (extSession != null &&
                localExecutor != null &&
                activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true
            ) {
                extSession.capture(
                    cancelBuilder.build(),
                    localExecutor,
                    object : CameraExtensionSession.ExtensionCaptureCallback() {}
                )
            }
        } catch (e: Exception) {
            Timber.d(e, "Best-effort AF unlock")
        }
    }

    private fun scheduleAfResetLocked() {
        val handler = synchronized(threadLock) { cameraHandler } ?: return
        handler.removeCallbacks(afResetRunnable)
        handler.postDelayed(afResetRunnable, AF_LOCK_RESET_DELAY_MS)
    }

    private fun cancelPendingAfResetLocked() {
        val handler = synchronized(threadLock) { cameraHandler } ?: return
        handler.removeCallbacks(afResetRunnable)
        handler.removeCallbacks(aeRelockRunnable)
    }

    private fun currentRequestConfig(): RequestConfigSnapshot {
        val resolvedZoom = if (activeLens == LensType.FRONT) {
            1.0f
        } else {
            customZoomRatio ?: LensSelectionPolicy.resolveZoomRatio(activeLens, _capabilities.value)
        }
        return RequestConfigSnapshot(
            zoomRatio = resolvedZoom,
            exposureOffset = exposureOffset.coerceIn(activeEvRange.first, activeEvRange.last),
            supportsOis = activeSupportsOis,
            supportsVideoStabilization = activeSupportsVideoStabilization,
            supportsPreviewStabilization = activeSupportsPreviewStabilization,
            isVideoMode = isVideoMode,
            videoStabilizationEnabled = videoStabilizationEnabled,
            hasFlashUnit = activeHasFlashUnit,
            supportsEdgeOff = activeSupportsEdgeOff,
            supportsContinuousVideoAf = activeSupportsContinuousVideoAf,
            supportsAutoAf = activeSupportsAutoAf,
            tapAfLockActive = isTapAfActive,
            aeLockEnabled = isAeAfLocked && !isAeLockSuspendedForEvDrag && activeSupportsAeLock,
            reduceEdgeSharpening = reduceEdgeSharpening,
            maxAfRegions = activeMaxAfRegions,
            maxAeRegions = activeMaxAeRegions,
            isoRange = activeIsoRange,
            shutterRangeNanos = activeShutterRange,
            maxFocusDiopters = activeMaxFocusDiopters,
            fallbackManualIso = lastMeteredIso,
            fallbackManualShutterNanos = lastMeteredExposureNanos,
            flashMode = flashMode,
            proOverrides = proOverrides,
            afRegion = if (activeMaxAfRegions > 0) pendingAfRegion else null,
            faceMeteringRegion = if (activeMaxAeRegions > 0) activeFaceMeteringRegion else null,
            jpegOrientationDegrees = AspectRatioCropMath.computeJpegOrientation(
                sensorOrientationDegrees = sensorOrientationDegrees,
                deviceRotationDegrees = deviceRotationDegrees,
                isFrontFacing = activeLens == LensType.FRONT
            ),
            supportedFaceDetectMode = activeFaceDetectMode,
            targetFpsRange = FpsRangeSelector.select(activeFpsRanges, targetVideoFps),
            supportedKeys = activeExtensionKeys
        )
    }

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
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
            if (!proOverrides.enabled || (proOverrides.iso == null && proOverrides.shutterTimeNanos == null)) {
                result.get(CaptureResult.SENSOR_SENSITIVITY)?.takeIf { it > 0 }?.let {
                    lastMeteredIso = it
                }
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.takeIf { it > 0L }?.let {
                    lastMeteredExposureNanos = it
                }
            }
            val nowMs = SystemClock.elapsedRealtime()
            val polledFaces = pollFacesIfDueLocked(result, nowMs)
            metricsExtractor.extractIfDue(
                result = result,
                sensorActiveArray = sensorActiveArray,
                activeLens = activeLens,
                nowMs = nowMs,
                preExtractedFaces = cachedFaces,
                hasPreExtractedFaces = true
            )?.let { metrics ->
                _sceneMetrics.value = metrics
            }
            if (polledFaces != null) {
                evaluateFaceMeteringLocked(polledFaces, nowMs)
            }
        }
    }

    private fun pollFacesIfDueLocked(
        result: TotalCaptureResult,
        nowMs: Long
    ): Array<Face>? {
        if (activeFaceDetectMode == CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) {
            cachedFaces = null
            return null
        }
        if (lastFacePollMs != 0L && nowMs >= lastFacePollMs && (nowMs - lastFacePollMs) < FACE_POLL_INTERVAL_MS) {
            return null
        }
        lastFacePollMs = nowMs
        val reportedMode = result.get(CaptureResult.STATISTICS_FACE_DETECT_MODE)
            ?: CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF
        val faces = if (reportedMode != CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF) {
            result.get(CaptureResult.STATISTICS_FACES)
        } else {
            null
        }
        cachedFaces = faces
        return faces ?: emptyArray()
    }

    private fun evaluateFaceMeteringLocked(
        rawFaces: Array<Face>,
        nowMs: Long
    ) {
        val manualExposureOrFocus = proOverrides.enabled && (
            proOverrides.iso != null ||
                proOverrides.shutterTimeNanos != null ||
                proOverrides.manualFocusDiopters != null
            )
        if (isTapAfActive || isAeAfLocked || pendingAfRegion != null || manualExposureOrFocus || activeMaxAeRegions <= 0) {
            if (activeFaceMeteringRegion != null) {
                activeFaceMeteringRegion = null
                faceMeteringTracker.reset()
            }
            return
        }
        val array = sensorActiveArray ?: return
        val sensorRegion = SensorRegion(array.left, array.top, array.right, array.bottom)
        val faces = rawFaces.map { face ->
            val b = face.bounds
            SensorRegion(b.left, b.top, b.right, b.bottom)
        }
        when (val update = faceMeteringTracker.evaluate(faces, sensorRegion, nowMs)) {
            FaceMeteringUpdate.NoChange -> Unit
            is FaceMeteringUpdate.ApplyRegion -> {
                val r = update.region
                activeFaceMeteringRegion = MeteringRectangle(
                    Rect(r.left, r.top, r.right, r.bottom),
                    FACE_METERING_WEIGHT
                )
                updateRepeatingRequestLocked()
            }
            FaceMeteringUpdate.ClearRegion -> {
                if (activeFaceMeteringRegion != null) {
                    activeFaceMeteringRegion = null
                    updateRepeatingRequestLocked()
                }
            }
        }
    }

    private fun processAePrecaptureResult(result: CaptureResult, isTotalResult: Boolean) {
        val precapture = pendingAePrecapture ?: return
        val ready = aePrecaptureTracker.onResult(
            frameNumber = result.frameNumber,
            aeState = result.get(CaptureResult.CONTROL_AE_STATE),
            flashMode = flashMode,
            isTotalResult = isTotalResult
        )
        if (ready) {
            precapture.complete(Unit)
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
        val handler = synchronized(threadLock) { cameraHandler }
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
        val handler = synchronized(threadLock) { cameraHandler }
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
        val handler = synchronized(threadLock) { cameraHandler }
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
        pendingAePrecapture?.complete(Unit)
        pendingAePrecapture = null
        pendingCapture?.complete(null)
        pendingCapture = null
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
        private const val CAMERA_THREAD_NAME = "GekkaCameraThread"
        private const val CAPTURE_TIMEOUT_MS = 8_000L
        private const val NIGHT_CAPTURE_TIMEOUT_MS = 15_000L
        private const val AE_PRECAPTURE_TIMEOUT_MS = 2_500L
        private const val AF_LOCK_RESET_DELAY_MS = 4_000L
        private const val AE_RELOCK_SETTLE_DELAY_MS = 250L
        private const val EXT_CLOSE_WATCHDOG_MS = 650L
        private const val EXT_REPEATING_MIN_INTERVAL_MS = 70L
        private const val MAX_STILL_IMAGES = 2
        private const val MAX_RAW_IMAGES = 6
        private const val MAX_ORGANIC_RAW_FRAMES = 5
        private const val FACE_METERING_WEIGHT = 700
        private const val FACE_POLL_INTERVAL_MS = 250L
    }
}
