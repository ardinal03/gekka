package com.aex.gekka.engine.camera

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraManager
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraSessionControllerTest {

    @Test
    fun `postToCamera does not block caller when previous release is still draining`() {
        val controller = CameraThreadController()
        val releaseStarted = CountDownLatch(1)
        val allowReleaseFinish = CountDownLatch(1)
        val newTaskRan = CountDownLatch(1)

        controller.postToCamera { /* start initial thread */ }
        controller.releaseAsync {
            releaseStarted.countDown()
            allowReleaseFinish.await(2, TimeUnit.SECONDS)
        }
        assertTrue(releaseStarted.await(1, TimeUnit.SECONDS))

        val startNs = System.nanoTime()
        controller.postToCamera {
            newTaskRan.countDown()
        }
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
        assertTrue("postToCamera blocked caller for ${elapsedMs}ms", elapsedMs < 200L)

        allowReleaseFinish.countDown()
        assertTrue(newTaskRan.await(2, TimeUnit.SECONDS))
        controller.releaseAsync {}
    }

    @Test
    fun `completePendingJpeg ignores stale timestamp and matches current capture timestamp`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val cameraManager = context.getSystemService(CameraManager::class.java)
        val handler = Handler(Looper.getMainLooper())
        val host = object : CameraCaptureCoordinator.CaptureHost {
            override val cameraDevice: CameraDevice? = null
            override val captureSession: CameraCaptureSession? = null
            override val extensionSession: CameraExtensionSession? = null
            override val imageReader: ImageReader? = null
            override val rawImageReader: ImageReader? = null
            override val previewSurface: Surface? = null
            override val activeCharacteristics: CameraCharacteristics? = null
            override val activeHasFlashUnit: Boolean = false
            override val activeLens: LensType = LensType.WIDE
            override val activeExtension: ExtensionMode = ExtensionMode.AUTO
            override val flashMode: FlashMode = FlashMode.OFF
            override val proOverrides: ProOverrides = ProOverrides()
            override val isSurfaceAttached: Boolean = true
            override val cameraHandler: Handler = handler
            override val cameraExecutor: Executor = Executor { it.run() }
            override val isAeAfLocked: Boolean = false
            override var isAeLockSuspendedForEvDrag: Boolean = false
            override fun currentRequestConfig(): RequestConfigSnapshot = defaultSnapshot()
            override fun postIfAlive(block: () -> Unit): Boolean = false
            override fun updateRepeatingRequestLocked() = Unit
        }
        val coordinator = CameraCaptureCoordinator(cameraManager, Dispatchers.Unconfined, host)

        val field = coordinator.javaClass.getDeclaredField("pendingCapture").apply { isAccessible = true }
        val deferred = CompletableDeferred<ByteArray?>()
        val pending = CameraCaptureCoordinator.PendingJpegCapture(
            id = 42L,
            deferred = deferred,
            expectedTimestampNs = 2_000L
        )
        field.set(coordinator, pending)

        // Stale frame from earlier capture (#1) must be ignored
        coordinator.completePendingJpeg(byteArrayOf(1, 2), imageTimestampNs = 1_000L)
        assertFalse(deferred.isCompleted)

        // Matching timestamp completes current capture (#2)
        val expectedBytes = byteArrayOf(3, 4, 5)
        coordinator.completePendingJpeg(expectedBytes, imageTimestampNs = 2_000L)
        assertTrue(deferred.isCompleted)
        assertEquals(expectedBytes.toList(), deferred.getCompleted()?.toList())

        coordinator.cancelPendingCaptures()
        assertNull(field.get(coordinator))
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
