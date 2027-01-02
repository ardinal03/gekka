package com.aex.gekka.engine.camera

import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.view.Surface
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.di.DefaultDispatcher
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
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardened Android Camera2 + Camera2 Extensions implementation of [CameraGateway].
 * Coordinates [CameraThreadController], [CameraSessionController], [CameraAfMeteringController],
 * and [CameraCaptureCoordinator] under single-thread Camera2 ownership.
 */
@Singleton
class CameraEngine @Inject constructor(
    cameraManager: CameraManager,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : CameraGateway {

    private val prober = CameraCapabilityProber(cameraManager)
    private val threadController = CameraThreadController()
    private val settings = CameraSettingsStore()
    private val metricsExtractor = SceneMetricsExtractor()

    @Volatile
    private var onPreviewBufferConfigured: ((Int, Int, Boolean) -> Unit)? = null

    @Volatile
    private var onSessionActive: (() -> Unit)? = null

    private val _capabilities = MutableStateFlow(DeviceCameraCapabilities(null, null))
    override val capabilities: StateFlow<DeviceCameraCapabilities> = _capabilities.asStateFlow()

    private val _sessionState = MutableStateFlow<CameraSessionState>(CameraSessionState.Idle)
    override val sessionState: StateFlow<CameraSessionState> = _sessionState.asStateFlow()

    private val _sceneMetrics = MutableStateFlow(SceneMetrics())
    override val sceneMetrics: StateFlow<SceneMetrics> = _sceneMetrics.asStateFlow()

    private val afMeteringController: CameraAfMeteringController = CameraAfMeteringController(
        object : CameraAfMeteringController.Host {
            override val characteristics: CameraCharacteristicsSnapshot get() = sessionController.characteristicsSnapshot
            override val uprightPreviewWidth: Int get() = sessionController.uprightPreviewWidth
            override val uprightPreviewHeight: Int get() = sessionController.uprightPreviewHeight
            override val activeLens: LensType get() = settings.activeLens
            override val proOverrides: ProOverrides get() = settings.proOverrides
            override val cameraDevice: CameraDevice? get() = sessionController.cameraDevice
            override val previewSurface: Surface? get() = sessionController.previewSurface
            override val captureSession: CameraCaptureSession? get() = sessionController.captureSession
            override val extensionSession: CameraExtensionSession? get() = sessionController.extensionSession
            override val activeExtensionKeys: Set<CaptureRequest.Key<*>>? get() = sessionController.activeExtensionKeys
            override val cameraHandler: Handler? get() = threadController.currentHandler
            override val cameraExecutor: Executor? get() = threadController.currentExecutor
            override fun hasManualProOverrides(): Boolean = settings.hasManualProOverrides()
            override fun postIfAlive(block: () -> Unit): Boolean = threadController.postIfAlive(block)
            override fun currentRequestConfig(): RequestConfigSnapshot = buildCurrentRequestConfig()
            override fun updateRepeatingRequestLocked() = sessionController.updateRepeatingRequestLocked()
        }
    )

    private val captureCoordinator: CameraCaptureCoordinator = CameraCaptureCoordinator(
        cameraManager = cameraManager,
        defaultDispatcher = defaultDispatcher,
        host = object : CameraCaptureCoordinator.CaptureHost {
            override val cameraDevice: CameraDevice? get() = sessionController.cameraDevice
            override val captureSession: CameraCaptureSession? get() = sessionController.captureSession
            override val extensionSession: CameraExtensionSession? get() = sessionController.extensionSession
            override val imageReader: ImageReader? get() = sessionController.imageReader
            override val rawImageReader: ImageReader? get() = sessionController.rawImageReader
            override val previewSurface: Surface? get() = sessionController.previewSurface
            override val activeCharacteristics: CameraCharacteristics? get() = sessionController.activeCharacteristics
            override val activeHasFlashUnit: Boolean get() = sessionController.characteristicsSnapshot.hasFlashUnit
            override val activeLens: LensType get() = settings.activeLens
            override val activeExtension: ExtensionMode get() = settings.activeExtension
            override val flashMode: FlashMode get() = settings.flashMode
            override val proOverrides: ProOverrides get() = settings.proOverrides
            override val isSurfaceAttached: Boolean get() = sessionController.isSurfaceAttached
            override val cameraHandler: Handler? get() = threadController.currentHandler
            override val cameraExecutor: Executor? get() = threadController.currentExecutor
            override val isAeAfLocked: Boolean get() = afMeteringController.isAeAfLocked
            override var isAeLockSuspendedForEvDrag: Boolean
                get() = afMeteringController.isAeLockSuspendedForEvDrag
                set(value) { afMeteringController.isAeLockSuspendedForEvDrag = value }
            override fun currentRequestConfig(): RequestConfigSnapshot = buildCurrentRequestConfig()
            override fun postIfAlive(block: () -> Unit): Boolean = threadController.postIfAlive(block)
            override fun updateRepeatingRequestLocked() = sessionController.updateRepeatingRequestLocked()
        }
    )

    private val previewCallback: CameraPreviewCallback = CameraPreviewCallback(
        settings = settings,
        afMeteringController = afMeteringController,
        captureCoordinator = captureCoordinator,
        metricsExtractor = metricsExtractor,
        getCharacteristicsSnapshot = { sessionController.characteristicsSnapshot },
        onSceneMetrics = { _sceneMetrics.value = it }
    )

    private val sessionController: CameraSessionController = CameraSessionController(
        cameraManager = cameraManager,
        threadController = threadController,
        settings = settings,
        afMeteringController = afMeteringController,
        captureCoordinator = captureCoordinator,
        previewCallback = previewCallback,
        getCapabilities = { _capabilities.value },
        getSessionState = { _sessionState.value },
        onSessionStateChanged = { _sessionState.value = it },
        onPreviewBufferConfigured = { w, h, isFront -> onPreviewBufferConfigured?.invoke(w, h, isFront) },
        onSessionActive = { onSessionActive?.invoke() },
        buildCurrentRequestConfig = { buildCurrentRequestConfig() }
    )

    override fun probeCapabilities(deviceIdentity: DeviceIdentity): DeviceCameraCapabilities {
        val caps = prober.probe(deviceIdentity)
        _capabilities.value = caps
        return caps
    }

    internal fun setPreviewBufferListener(listener: ((uprightWidth: Int, uprightHeight: Int, isFront: Boolean) -> Unit)?) {
        onPreviewBufferConfigured = listener
    }

    internal fun setSessionActiveListener(listener: (() -> Unit)?) {
        onSessionActive = listener
    }

    internal fun attachPreviewSurface(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        threadController.postToCamera {
            sessionController.attachPreviewSurfaceLocked(surfaceTexture, width, height)
        }
    }

    internal fun detachPreviewSurface(expectedTexture: SurfaceTexture? = null) {
        threadController.postIfAlive {
            sessionController.detachPreviewSurfaceLocked(expectedTexture)
        }
    }

    override fun setLens(lens: LensType) {
        threadController.postToCamera {
            val previousLens = settings.activeLens
            val resolved = LensSelectionPolicy.resolveLens(lens, previousLens, _capabilities.value)
            val wasFront = previousLens == LensType.FRONT
            val isNowFront = resolved == LensType.FRONT
            settings.activeLens = resolved
            settings.customZoomRatio = null
            afMeteringController.clearOnLensChange()

            if (!sessionController.isSurfaceAttached) return@postToCamera
            val targetCameraId = sessionController.resolveTargetCameraId(resolved)
            val alreadyOpeningSameCamera = sessionController.cameraDevice == null &&
                _sessionState.value == CameraSessionState.Opening &&
                targetCameraId != null &&
                sessionController.activeCameraId == targetCameraId
            if (wasFront != isNowFront || (sessionController.cameraDevice == null && !alreadyOpeningSameCamera)) {
                if (sessionController.extensionSession != null || sessionController.isClosingExtensionSession) {
                    sessionController.beginExtensionCloseForTransitionLocked(reopenCamera = true)
                } else {
                    sessionController.openOrReconfigureLocked(forceSurfaceRebuild = true)
                }
            } else if (sessionController.cameraDevice != null) {
                afMeteringController.cancelAfLockLocked()
                sessionController.updateRepeatingRequestLocked()
            }
        }
    }

    override fun setZoomRatio(zoomRatio: Float) {
        if (!zoomRatio.isFinite()) return
        threadController.postIfAlive {
            if (settings.activeLens == LensType.FRONT) return@postIfAlive
            val caps = _capabilities.value
            val minZ = caps.minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
            val maxZ = caps.maxZoomRatio.takeIf { it.isFinite() && it >= minZ }?.coerceAtMost(10f) ?: minZ
            val clamped = zoomRatio.coerceIn(minZ, maxZ)
            if (settings.customZoomRatio == clamped) return@postIfAlive
            settings.customZoomRatio = clamped
            sessionController.updateRepeatingRequestLocked()
        }
    }

    override fun setExtensionMode(mode: ExtensionMode) {
        threadController.postToCamera {
            settings.requestedExtension = LensSelectionPolicy.resolveExtension(mode, _capabilities.value)
            settings.failedExtension = null
            sessionController.reconcileSessionExtensionLocked()
        }
    }

    override fun setExposureOffset(evSteps: Int) {
        threadController.postToCamera {
            if (settings.exposureOffset == evSteps) return@postToCamera
            settings.exposureOffset = evSteps
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            sessionController.updateRepeatingRequestLocked()
        }
    }

    override fun setReduceEdgeSharpening(enabled: Boolean) {
        threadController.postToCamera {
            if (settings.reduceEdgeSharpening == enabled) return@postToCamera
            settings.reduceEdgeSharpening = enabled
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            sessionController.updateRepeatingRequestLocked()
        }
    }

    override fun setFlashMode(mode: FlashMode) {
        threadController.postToCamera {
            if (settings.flashMode == mode) return@postToCamera
            settings.flashMode = mode
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            if (!sessionController.reconcileSessionExtensionLocked()) {
                sessionController.updateRepeatingRequestLocked()
            }
        }
    }

    override fun setProOverrides(overrides: ProOverrides) {
        threadController.postToCamera {
            if (settings.proOverrides == overrides) return@postToCamera
            settings.proOverrides = overrides
            afMeteringController.clearOnProOverridesChanged(overrides)
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            if (!sessionController.reconcileSessionExtensionLocked()) {
                sessionController.updateRepeatingRequestLocked()
            }
        }
    }

    override fun setDeviceRotationDegrees(degrees: Int) {
        settings.deviceRotationDegrees = ((degrees % 360) + 360) % 360
    }

    override fun setTargetVideoFps(fps: Int?) {
        val normalized = fps?.takeIf { it > 0 }
        threadController.postToCamera {
            if (settings.targetVideoFps == normalized) return@postToCamera
            settings.targetVideoFps = normalized
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            sessionController.updateRepeatingRequestLocked()
        }
    }

    override fun setVideoMode(enabled: Boolean) {
        threadController.postToCamera {
            if (settings.isVideoMode == enabled) return@postToCamera
            settings.isVideoMode = enabled
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            if (settings.organicRawEnabled && settings.activeLens != LensType.FRONT) {
                sessionController.reconcileSessionExtensionLocked(forceStreamRebuild = true)
            } else {
                sessionController.updateRepeatingRequestLocked()
            }
        }
    }

    override fun setVideoStabilizationEnabled(enabled: Boolean) {
        threadController.postToCamera {
            if (settings.videoStabilizationEnabled == enabled) return@postToCamera
            settings.videoStabilizationEnabled = enabled
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            sessionController.updateRepeatingRequestLocked()
        }
    }

    override fun setOrganicRawEnabled(enabled: Boolean) {
        threadController.postToCamera {
            if (settings.organicRawEnabled == enabled) return@postToCamera
            settings.organicRawEnabled = enabled
            if (!sessionController.isSurfaceAttached || sessionController.cameraDevice == null) return@postToCamera
            if (!settings.isVideoMode && settings.activeLens != LensType.FRONT) {
                sessionController.reconcileSessionExtensionLocked(forceStreamRebuild = true)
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
            sessionController.releaseAllLocked()
        }
    }

    private fun buildCurrentRequestConfig(): RequestConfigSnapshot =
        settings.buildRequestConfig(
            capabilities = _capabilities.value,
            chars = sessionController.characteristicsSnapshot,
            isTapAfActive = afMeteringController.isTapAfActive,
            isAeAfLocked = afMeteringController.isAeAfLocked,
            isAeLockSuspendedForEvDrag = afMeteringController.isAeLockSuspendedForEvDrag,
            pendingAfRegion = afMeteringController.pendingAfRegion,
            activeFaceMeteringRegion = afMeteringController.activeFaceMeteringRegion,
            supportedKeys = sessionController.activeExtensionKeys
        )
}
