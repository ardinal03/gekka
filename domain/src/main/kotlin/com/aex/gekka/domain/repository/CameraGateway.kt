package com.aex.gekka.domain.repository

import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.SceneMetrics
import kotlinx.coroutines.flow.StateFlow

/**
 * Pure domain port abstracting Android Camera2 / CameraX hardware control.
 * Implemented by `:engine` (`CameraEngine`).
 */
interface CameraGateway {
    val capabilities: StateFlow<DeviceCameraCapabilities>
    val sessionState: StateFlow<CameraSessionState>
    val sceneMetrics: StateFlow<SceneMetrics>

    fun probeCapabilities(deviceIdentity: DeviceIdentity): DeviceCameraCapabilities
    fun setLens(lens: LensType)
    fun setZoomRatio(zoomRatio: Float)
    fun setExtensionMode(mode: ExtensionMode)
    fun setExposureOffset(evSteps: Int)
    fun setReduceEdgeSharpening(enabled: Boolean)
    fun setFlashMode(mode: FlashMode)
    fun setProOverrides(overrides: ProOverrides)
    fun setDeviceRotationDegrees(degrees: Int)
    fun setTargetVideoFps(fps: Int?)
    fun setVideoMode(enabled: Boolean) {}
    fun setVideoStabilizationEnabled(enabled: Boolean) {}
    fun triggerTapToFocus(normalizedX: Float, normalizedY: Float)
    fun triggerTapToFocus(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) = triggerTapToFocus(normalizedX, normalizedY)
    fun canLockAeAf(): Boolean = true
    fun lockAeAf(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int = 0,
        viewportHeight: Int = 0
    ) = triggerTapToFocus(normalizedX, normalizedY, viewportWidth, viewportHeight)
    fun unlockAeAf() {}
    fun setAeLockSuspendedForEvDrag(suspended: Boolean) {}
    fun setOrganicRawEnabled(enabled: Boolean) {}
    suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit = {}
    ): OrganicCaptureResult? = null
    suspend fun captureJpegBytes(): ByteArray?
    fun acquireSessionToken(): Long = 0L
    fun releaseSession(token: Long) = release()
    fun release()
}
