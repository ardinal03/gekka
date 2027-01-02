package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.media.ImageReader
import android.os.Handler
import android.view.Surface
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
class StillJpegCaptureRunnerTest {

    @Test
    fun `cancelling capture before queued postIfAlive runs skips precapture trigger and leaves AE lock clean`() = runTest {
        val queuedBlocks = mutableListOf<() -> Unit>()
        var pendingJpeg: CameraCaptureCoordinator.PendingJpegCapture? = null
        var pendingPrecapture: CompletableDeferred<Unit>? = null
        val host = object : CameraCaptureCoordinator.CaptureHost {
            override val cameraDevice: CameraDevice? = null
            override val captureSession: CameraCaptureSession? = null
            override val extensionSession: CameraExtensionSession? = null
            override val imageReader: ImageReader? = null
            override val rawImageReader: ImageReader? = null
            override val previewSurface: Surface? = null
            override val activeCharacteristics: CameraCharacteristics? = null
            override val activeHasFlashUnit: Boolean = true
            override val activeLens: LensType = LensType.WIDE
            override val activeExtension: ExtensionMode = ExtensionMode.AUTO
            override val flashMode: FlashMode = FlashMode.ON
            override val proOverrides: ProOverrides = ProOverrides()
            override val isSurfaceAttached: Boolean = true
            override val cameraHandler: Handler? = null
            override val cameraExecutor: Executor? = null
            override val isAeAfLocked: Boolean = true
            override var isAeLockSuspendedForEvDrag: Boolean = false
            override fun currentRequestConfig(): RequestConfigSnapshot = RequestConfigSnapshot(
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
                flashMode = FlashMode.ON,
                proOverrides = ProOverrides(),
                afRegion = null,
                jpegOrientationDegrees = 0
            )
            override fun postIfAlive(block: () -> Unit): Boolean {
                queuedBlocks.add(block)
                return true
            }
            override fun updateRepeatingRequestLocked() = Unit
        }
        val runner = StillJpegCaptureRunner(
            host = host,
            aePrecaptureTracker = AePrecaptureTracker(),
            nextCaptureId = { 1L },
            onPendingJpegChanged = { pendingJpeg = it },
            clearPendingJpegIfSame = { if (pendingJpeg?.id == it.id) pendingJpeg = null },
            onPendingAePrecaptureChanged = { pendingPrecapture = it },
            getPendingAePrecapture = { pendingPrecapture },
            processAePrecaptureResult = { _, _ -> }
        )

        val job = launch { runner.capture() }
        // Advance until runAePrecaptureIfNeeded posts its block and suspends on precapture.await()
        advanceUntilIdle()
        assertTrue(queuedBlocks.isNotEmpty())

        // Cancel coroutine BEFORE the posted cameraHandler block executes
        job.cancel()
        advanceUntilIdle()

        // Now flush queued cameraHandler block; it must observe precaptureCancelled == true
        queuedBlocks.forEach { it.invoke() }

        assertFalse(host.isAeLockSuspendedForEvDrag)
        assertNull(pendingPrecapture)
        assertNull(pendingJpeg)
    }
}
