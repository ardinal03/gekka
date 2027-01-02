package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraAfAndRawTest {

    @Test
    fun `clearOnProOverridesChanged clears tap AF state even when manualFocusDiopters is null`() {
        val handler = Handler(Looper.getMainLooper())
        val host = object : CameraAfMeteringController.Host {
            override val characteristics: CameraCharacteristicsSnapshot = CameraCharacteristicsSnapshot(
                sensorActiveArray = Rect(0, 0, 4000, 3000)
            )
            override val uprightPreviewWidth: Int = 1080
            override val uprightPreviewHeight: Int = 1440
            override val activeLens: LensType = LensType.WIDE
            override val proOverrides: ProOverrides = ProOverrides()
            override val cameraDevice: CameraDevice? = null
            override val previewSurface: Surface? = null
            override val captureSession: CameraCaptureSession? = null
            override val extensionSession: CameraExtensionSession? = null
            override val activeExtensionKeys: Set<CaptureRequest.Key<*>>? = null
            override val cameraHandler: Handler = handler
            override val cameraExecutor: Executor = Executor { it.run() }
            override fun hasManualProOverrides(): Boolean = false
            override fun postIfAlive(block: () -> Unit): Boolean = false
            override fun currentRequestConfig(): RequestConfigSnapshot = defaultSnapshot()
            override fun updateRepeatingRequestLocked() = Unit
        }
        val controller = CameraAfMeteringController(host)

        val tapActiveField = controller.javaClass.getDeclaredField("isTapAfActive").apply { isAccessible = true }
        val pendingAfField = controller.javaClass.getDeclaredField("pendingAfRegion").apply { isAccessible = true }
        tapActiveField.setBoolean(controller, true)
        pendingAfField.set(controller, MeteringRectangle(0, 0, 100, 100, 1))

        controller.clearOnProOverridesChanged(ProOverrides(enabled = true, iso = 800, manualFocusDiopters = null))

        assertFalse(controller.isTapAfActive)
        assertNull(controller.pendingAfRegion)
    }

    @Test
    fun `clearOnSurfaceDetached resets isAeLockSuspendedForEvDrag`() {
        val handler = Handler(Looper.getMainLooper())
        val host = object : CameraAfMeteringController.Host {
            override val characteristics: CameraCharacteristicsSnapshot = CameraCharacteristicsSnapshot()
            override val uprightPreviewWidth: Int = 1080
            override val uprightPreviewHeight: Int = 1440
            override val activeLens: LensType = LensType.WIDE
            override val proOverrides: ProOverrides = ProOverrides()
            override val cameraDevice: CameraDevice? = null
            override val previewSurface: Surface? = null
            override val captureSession: CameraCaptureSession? = null
            override val extensionSession: CameraExtensionSession? = null
            override val activeExtensionKeys: Set<CaptureRequest.Key<*>>? = null
            override val cameraHandler: Handler = handler
            override val cameraExecutor: Executor = Executor { it.run() }
            override fun hasManualProOverrides(): Boolean = false
            override fun postIfAlive(block: () -> Unit): Boolean = false
            override fun currentRequestConfig(): RequestConfigSnapshot = defaultSnapshot()
            override fun updateRepeatingRequestLocked() = Unit
        }
        val controller = CameraAfMeteringController(host)
        controller.isAeLockSuspendedForEvDrag = true

        controller.clearOnSurfaceDetached()

        assertFalse(controller.isAeLockSuspendedForEvDrag)
    }

    @Test
    fun `buildMeteringRectangle guards active arrays smaller than 2x2`() {
        val rect = CaptureRequestConfigurator.buildMeteringRectangle(
            sensorActiveArray = Rect(0, 0, 1, 1),
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            sensorOrientationDegrees = 90,
            isFrontFacing = false
        )
        assertEquals(0, rect.meteringWeight)
        assertEquals(0, rect.width)
        assertEquals(0, rect.height)
    }

    private fun defaultSnapshot(): RequestConfigSnapshot = RequestConfigSnapshot(
        zoomRatio = 1f,
        exposureOffset = 0,
        supportsOis = false,
        supportsEdgeOff = false,
        reduceEdgeSharpening = false,
        maxAfRegions = 1,
        maxAeRegions = 1,
        isoRange = 100..3200,
        shutterRangeNanos = 1_000_000L..1_000_000_000L,
        maxFocusDiopters = 10f,
        flashMode = FlashMode.OFF,
        proOverrides = ProOverrides(),
        afRegion = null,
        jpegOrientationDegrees = 0
    )
}
