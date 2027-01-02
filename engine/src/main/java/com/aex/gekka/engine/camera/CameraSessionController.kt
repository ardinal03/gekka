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
import android.hardware.camera2.params.ExtensionSessionConfiguration
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.LensType
import timber.log.Timber
import java.util.concurrent.Executor

/**
 * Owns Camera2 device/session/stream lifecycle, Extension fallback, and repeating request updates.
 * All `*Locked` methods run strictly on the dedicated Camera2 handler thread.
 */
internal class CameraSessionController(
    private val cameraManager: CameraManager,
    private val threadController: CameraThreadController,
    private val settings: CameraSettingsStore,
    private val afMeteringController: CameraAfMeteringController,
    private val captureCoordinator: CameraCaptureCoordinator,
    private val previewCallback: CameraPreviewCallback,
    private val getCapabilities: () -> DeviceCameraCapabilities,
    private val getSessionState: () -> CameraSessionState,
    private val onSessionStateChanged: (CameraSessionState) -> Unit,
    private val onPreviewBufferConfigured: (Int, Int, Boolean) -> Unit,
    private val onSessionActive: () -> Unit,
    private val buildCurrentRequestConfig: () -> RequestConfigSnapshot
) {

    var cameraDevice: CameraDevice? = null
        private set

    @Volatile
    var captureSession: CameraCaptureSession? = null
        private set

    @Volatile
    var extensionSession: CameraExtensionSession? = null
        private set

    private var closingExtensionSession: CameraExtensionSession? = null

    @Volatile
    var activeExtensionKeys: Set<CaptureRequest.Key<*>>? = null
        private set

    var imageReader: ImageReader? = null
        private set
    var rawImageReader: ImageReader? = null
        private set
    var previewSurface: Surface? = null
        private set
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewWidth: Int = 1440
    private var previewHeight: Int = 1080
    var uprightPreviewWidth: Int = 1080
        private set
    var uprightPreviewHeight: Int = 1440
        private set
    var activeCameraId: String? = null
        private set
    @Volatile
    var activeCharacteristics: CameraCharacteristics? = null
        private set

    @Volatile
    var characteristicsSnapshot: CameraCharacteristicsSnapshot = CameraCharacteristicsSnapshot()
        private set

    var isSurfaceAttached: Boolean = false
        private set
    var isClosingExtensionSession: Boolean = false
        private set
    private var openGeneration: Long = 0L
    private var sessionGeneration: Long = 0L
    private var configuringExtension: ExtensionMode? = null
    private var streamsBuiltForExtension: ExtensionMode = ExtensionMode.AUTO
    private var streamsBuiltForRaw: Boolean = false
    private var previewSurfaceBoundTexture: SurfaceTexture? = null
    private var transientRetryCount: Int = 0
    private var pendingReconfigureAfterClose: Boolean = false
    private var pendingCameraReopenAfterClose: Boolean = false
    private var lastAppliedRequestConfig: RequestConfigSnapshot? = null
    private var lastExtRepeatingMs: Long = 0L

    private val deferredExtRepeatingRunnable = Runnable {
        updateRepeatingRequestLocked(force = true)
    }

    private val extCloseWatchdogRunnable = Runnable {
        onExtensionSessionClosedLocked()
    }

    fun attachPreviewSurfaceLocked(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        val w = width.coerceAtLeast(320)
        val h = height.coerceAtLeast(240)
        val sameTexture = previewSurfaceTexture === surfaceTexture
        val sameSize = previewWidth == w && previewHeight == h
        val isOpeningOrOpen = (
            cameraDevice != null && (
                captureSession != null ||
                    extensionSession != null ||
                    configuringExtension != null ||
                    isClosingExtensionSession
                )
            ) || getSessionState() == CameraSessionState.Opening
        if (isSurfaceAttached && sameTexture && sameSize && isOpeningOrOpen) {
            return
        }
        previewSurfaceTexture = surfaceTexture
        previewWidth = w
        previewHeight = h
        isSurfaceAttached = true
        transientRetryCount = 0
        openOrReconfigureLocked(forceSurfaceRebuild = !sameTexture || !sameSize)
    }

    fun detachPreviewSurfaceLocked(expectedTexture: SurfaceTexture? = null) {
        if (expectedTexture != null && previewSurfaceTexture !== expectedTexture) {
            return
        }
        isSurfaceAttached = false
        openGeneration++
        sessionGeneration++
        afMeteringController.clearOnSurfaceDetached()
        closeSessionAndDeviceLocked()
        previewSurface?.release()
        previewSurface = null
        previewSurfaceBoundTexture = null
        previewSurfaceTexture = null
        onSessionStateChanged(CameraSessionState.Idle)
    }

    fun releaseAllLocked() {
        isSurfaceAttached = false
        openGeneration++
        sessionGeneration++
        transientRetryCount = 0
        afMeteringController.resetOnRelease()
        closeSessionAndDeviceLocked()
        previewSurface?.release()
        previewSurface = null
        previewSurfaceBoundTexture = null
        previewSurfaceTexture = null
        streamsBuiltForExtension = ExtensionMode.AUTO
        streamsBuiltForRaw = false
        settings.resetOnRelease()
        captureCoordinator.resetOnRelease()
        onSessionStateChanged(CameraSessionState.Idle)
    }

    fun resolveTargetCameraId(lens: LensType): String? {
        val caps = getCapabilities()
        return if (lens == LensType.FRONT) {
            caps.frontCameraId ?: caps.backCameraId
        } else {
            caps.backCameraId ?: caps.frontCameraId
        }
    }

    @SuppressLint("MissingPermission")
    fun openOrReconfigureLocked(forceSurfaceRebuild: Boolean) {
        if (!isSurfaceAttached || previewSurfaceTexture == null) return
        val targetCameraId = resolveTargetCameraId(settings.activeLens) ?: run {
            onSessionStateChanged(CameraSessionState.Error("No camera available on device."))
            return
        }

        val existingDevice = cameraDevice
        if (existingDevice != null && activeCameraId == targetCameraId) {
            if (forceSurfaceRebuild) {
                if (extensionSession != null || isClosingExtensionSession) {
                    beginExtensionCloseForTransitionLocked(reopenCamera = false)
                    return
                }
                closeSessionsOnlyLocked()
                rebuildStreamsForCurrentConfigLocked()
            }
            configureCaptureSessionLocked(existingDevice)
            return
        }

        closeSessionAndDeviceLocked()
        activeCameraId = targetCameraId
        settings.failedExtension = null
        val generation = ++openGeneration
        onSessionStateChanged(CameraSessionState.Opening)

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
                        transientRetryCount = 0
                        cameraDevice = camera
                        val desiredExt = settings.effectiveSessionExtension()
                        val extConst = mapExtensionConstant(desiredExt)
                        val expectedStreamExt = if (extConst != null &&
                            isExtensionSupportedOnCamera(camera.id, extConst)
                        ) {
                            desiredExt
                        } else {
                            ExtensionMode.AUTO
                        }
                        val expectedRaw = shouldAttachRawFor(expectedStreamExt)
                        if (streamsBuiltForExtension != expectedStreamExt || streamsBuiltForRaw != expectedRaw) {
                            rebuildStreamsForCurrentConfigLocked()
                        }
                        configureCaptureSessionLocked(camera)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        val wasNullDevice = cameraDevice == null
                        if (cameraDevice === camera || generation == openGeneration) {
                            closeSessionAndDeviceLocked()
                            if (wasNullDevice) {
                                safeClose { camera.close() }
                            }
                            onSessionStateChanged(CameraSessionState.Idle)
                        } else {
                            safeClose { camera.close() }
                        }
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        val wasNullDevice = cameraDevice == null
                        if (cameraDevice === camera || generation == openGeneration) {
                            closeSessionAndDeviceLocked()
                            if (wasNullDevice) {
                                safeClose { camera.close() }
                            }
                            val isTransient = error == CameraDevice.StateCallback.ERROR_CAMERA_IN_USE ||
                                error == CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE
                            if (isTransient && isSurfaceAttached && transientRetryCount < MAX_TRANSIENT_RETRIES) {
                                transientRetryCount++
                                onSessionStateChanged(CameraSessionState.Opening)
                                localHandler.postDelayed(
                                    {
                                        if (isSurfaceAttached && cameraDevice == null) {
                                            openOrReconfigureLocked(forceSurfaceRebuild = false)
                                        }
                                    },
                                    TRANSIENT_RETRY_DELAY_MS
                                )
                            } else {
                                onSessionStateChanged(CameraSessionState.Error("Camera2 error ($error)"))
                            }
                        } else {
                            safeClose { camera.close() }
                        }
                    }
                },
                localHandler
            )
        }.onFailure { err ->
            Timber.w(err, "Failed to open camera device")
            closeSessionAndDeviceLocked()
            activeCameraId = null
            onSessionStateChanged(CameraSessionState.Error("Camera unavailable or permission denied."))
        }
    }

    fun reconcileSessionExtensionLocked(forceStreamRebuild: Boolean = false): Boolean {
        val device = cameraDevice ?: return false
        if (!isSurfaceAttached) return false
        val desired = settings.effectiveSessionExtension()
        val effectiveCurrent = configuringExtension ?: settings.activeExtension

        if (isClosingExtensionSession) {
            pendingReconfigureAfterClose = true
            return true
        }
        if (!forceStreamRebuild &&
            desired == effectiveCurrent &&
            (extensionSession != null || captureSession != null || configuringExtension != null)
        ) {
            return false
        }
        if (extensionSession != null) {
            beginExtensionCloseForTransitionLocked(reopenCamera = false)
        } else if (configuringExtension != null && configuringExtension != ExtensionMode.AUTO) {
            if (forceStreamRebuild) {
                pendingReconfigureAfterClose = true
            }
            return true
        } else {
            closeSessionsOnlyLocked()
            rebuildStreamsForCurrentConfigLocked()
            configureCaptureSessionLocked(device)
        }
        return true
    }

    fun rebuildStreamsForCurrentConfigLocked() {
        val st = previewSurfaceTexture ?: return
        val chars = activeCharacteristics
        val cameraId = activeCameraId
        val desiredExt = settings.effectiveSessionExtension()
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
        try {
            st.setDefaultBufferSize(previewSize.width, previewSize.height)
            val swapped = characteristicsSnapshot.sensorOrientationDegrees == 90 ||
                characteristicsSnapshot.sensorOrientationDegrees == 270
            val uprightW = if (swapped) previewSize.height else previewSize.width
            val uprightH = if (swapped) previewSize.width else previewSize.height
            uprightPreviewWidth = uprightW.coerceAtLeast(1)
            uprightPreviewHeight = uprightH.coerceAtLeast(1)
            onPreviewBufferConfigured(uprightW, uprightH, settings.activeLens == LensType.FRONT)
            if (previewSurface == null ||
                previewSurface?.isValid != true ||
                previewSurfaceBoundTexture !== st
            ) {
                previewSurface?.release()
                previewSurface = Surface(st)
                previewSurfaceBoundTexture = st
            }
        } catch (e: IllegalStateException) {
            Timber.w(e, "Preview SurfaceTexture released during stream rebuild")
            onSessionStateChanged(CameraSessionState.Error("Preview surface unavailable."))
            return
        } catch (e: Surface.OutOfResourcesException) {
            Timber.w(e, "Out of resources creating preview Surface")
            onSessionStateChanged(CameraSessionState.Error("Preview surface unavailable."))
            return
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
                val image = try {
                    reader.acquireLatestImage()
                } catch (e: IllegalStateException) {
                    Timber.w(e, "Failed to acquire JPEG image from ImageReader")
                    captureCoordinator.completePendingJpeg(null)
                    null
                } ?: return@setOnImageAvailableListener
                try {
                    val timestampNs = image.timestamp
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    captureCoordinator.completePendingJpeg(bytes, timestampNs)
                } catch (e: IllegalStateException) {
                    Timber.w(e, "Failed to read captured JPEG image bytes")
                    captureCoordinator.completePendingJpeg(null)
                } catch (e: java.nio.BufferUnderflowException) {
                    Timber.w(e, "Failed to read captured JPEG image bytes")
                    captureCoordinator.completePendingJpeg(null)
                } catch (oom: OutOfMemoryError) {
                    Timber.e(oom, "OOM allocating captured JPEG byte array")
                    captureCoordinator.completePendingJpeg(null)
                } finally {
                    image.close()
                }
            }, localHandler)
        }

        safeClose { rawImageReader?.setOnImageAvailableListener(null, null) }
        safeClose { rawImageReader?.close() }
        rawImageReader = null
        val shouldAttachRaw = shouldAttachRawFor(desiredExt)
        streamsBuiltForRaw = shouldAttachRaw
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

    fun configureCaptureSessionLocked(camera: CameraDevice) {
        closeSessionsOnlyLocked()
        val prevSurface = previewSurface ?: return
        val stillSurface = imageReader?.surface ?: return
        val localExecutor = threadController.currentExecutor ?: return
        val currentSessionGen = ++sessionGeneration

        val desiredExt = settings.effectiveSessionExtension()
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
                }.getOrNull() ?: emptySet()
            } else {
                emptySet()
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
                        settings.activeExtension = targetExtension
                        lastAppliedRequestConfig = null
                        if (settings.effectiveSessionExtension() != targetExtension) {
                            beginExtensionCloseForTransitionLocked(reopenCamera = false)
                        } else {
                            updateRepeatingRequestLocked(force = true)
                            onSessionActive()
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
        settings.failedExtension = failed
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
                    settings.activeExtension = ExtensionMode.AUTO
                    lastAppliedRequestConfig = null
                    val desiredNow = settings.effectiveSessionExtension()
                    if (desiredNow != ExtensionMode.AUTO &&
                        mapExtensionConstant(desiredNow)?.let { isExtensionSupportedOnCamera(camera.id, it) } == true
                    ) {
                        closeSessionsOnlyLocked()
                        rebuildStreamsForCurrentConfigLocked()
                        configureCaptureSessionLocked(camera)
                    } else {
                        updateRepeatingRequestLocked(force = true)
                        onSessionActive()
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    if (expectedSessionGen == sessionGeneration) {
                        configuringExtension = null
                        onSessionStateChanged(CameraSessionState.Error("Failed to configure Camera2 session."))
                    }
                }
            }
        )
        runCatching { camera.createCaptureSession(sessionConfig) }
            .onFailure { err ->
                configuringExtension = null
                onSessionStateChanged(CameraSessionState.Error(err.message ?: "Session creation error."))
            }
    }

    fun updateRepeatingRequestLocked(force: Boolean = false) {
        val device = cameraDevice ?: return
        val prevSurface = previewSurface ?: return
        if (!isSurfaceAttached || isClosingExtensionSession) return
        val extSession = extensionSession
        val stdSession = captureSession
        if (extSession == null && stdSession == null) return
        val localExecutor = threadController.currentExecutor ?: return
        val localHandler = threadController.currentHandler ?: return
        val rawConfig = buildCurrentRequestConfig()
        val config = if (extSession != null) settings.filterForExtensionSession(rawConfig) else rawConfig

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
                    previewCallback.createExtensionCallback()
                )
                lastExtRepeatingMs = SystemClock.elapsedRealtime()
            } else {
                stdSession?.setRepeatingRequest(
                    builder.build(),
                    previewCallback.standardCallback,
                    localHandler
                )
            }
            lastAppliedRequestConfig = config
            onSessionStateChanged(
                CameraSessionState.Active(
                    activeLens = settings.activeLens,
                    activeExtension = settings.activeExtension,
                    zoomRatio = config.zoomRatio
                )
            )
        } catch (err: CameraAccessException) {
            Timber.w(err, "CameraAccessException starting repeating request")
            onSessionStateChanged(CameraSessionState.Error("Camera access error."))
        } catch (e: IllegalStateException) {
            Timber.d(e, "Session closed mid-reconfigure; next openOrReconfigureLocked recovers")
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Invalid repeating request parameter during reconfigure")
        }
    }

    fun beginExtensionCloseForTransitionLocked(reopenCamera: Boolean) {
        captureCoordinator.cancelPendingCaptures()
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

    fun closeSessionsOnlyLocked() {
        captureCoordinator.cancelPendingCaptures()
        val handler = threadController.currentHandler
        handler?.removeCallbacks(deferredExtRepeatingRunnable)
        handler?.removeCallbacks(extCloseWatchdogRunnable)
        sessionGeneration++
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
        } catch (e: CameraAccessException) {
            Timber.d(e, "Best-effort Camera2 resource teardown")
        } catch (e: IllegalStateException) {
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

    private fun shouldAttachRawFor(desiredExt: ExtensionMode): Boolean =
        settings.organicRawEnabled &&
            getCapabilities().supportsRawSensor &&
            !settings.isVideoMode &&
            settings.activeLens != LensType.FRONT &&
            desiredExt == ExtensionMode.AUTO

    private companion object {
        const val EXT_CLOSE_WATCHDOG_MS = 650L
        const val EXT_REPEATING_MIN_INTERVAL_MS = 70L
        const val TRANSIENT_RETRY_DELAY_MS = 350L
        const val MAX_TRANSIENT_RETRIES = 1
        const val MAX_STILL_IMAGES = 2
        const val MAX_RAW_IMAGES = 6
    }
}
