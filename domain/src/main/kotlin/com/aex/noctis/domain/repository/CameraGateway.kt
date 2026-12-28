package com.aex.noctis.domain.repository

import com.aex.noctis.domain.model.CameraSessionState
import com.aex.noctis.domain.model.DeviceCameraCapabilities
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.ExtensionMode
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.ProOverrides
import com.aex.noctis.domain.model.SceneMetrics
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
    fun triggerTapToFocus(normalizedX: Float, normalizedY: Float)
    fun triggerTapToFocus(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) = triggerTapToFocus(normalizedX, normalizedY)
    suspend fun captureJpegBytes(): ByteArray?
    fun release()
}
