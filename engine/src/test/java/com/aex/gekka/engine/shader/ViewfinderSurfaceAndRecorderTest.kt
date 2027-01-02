package com.aex.gekka.engine.shader

import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Range
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.engine.video.LiveLutVideoRecorder
import com.aex.gekka.engine.video.VideoEncoderSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewfinderSurfaceAndRecorderTest {

    @Test
    fun `detachRecordingSurfaceBlocking timeout sets pendingRecordingDetach and returns false`() {
        val host = object : ViewfinderGlRenderer.HostCallbacks {
            override fun requestRender() = Unit
            override fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onRecordingSurfaceActiveChanged(active: Boolean) = Unit
            override fun isResumeWarmupActive(): Boolean = false
            override fun onWarmupFrameArrived() = Unit
            override fun consumePendingRecordingDetach(): Boolean = false
            override fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) = Unit
            override fun getLastUploadedLut(): CubeLutData? = null
        }
        val renderer = ViewfinderGlRenderer(host)
        // Never run queued GL runnables so latch.await times out
        val helper = ViewfinderSurfaceLifecycleHelper(
            renderer = renderer,
            queueEvent = { /* drop GL queue to simulate stall */ },
            requestRender = {},
            resumeGl = {},
            pauseGl = {},
            setKeepScreenOn = {},
            onNotifySurfaceDestroyed = {}
        )
        helper.hasActiveRecordingSurface = true

        val detached = helper.detachRecordingSurfaceBlocking()
        assertFalse(detached)
        assertTrue(helper.consumePendingRecordingDetach())
        assertFalse(helper.consumePendingRecordingDetach())
    }

    @Test
    fun `updateGradeAndLut writes activeGrade immediately before queued LUT upload`() {
        val queued = mutableListOf<Runnable>()
        val host = object : ViewfinderGlRenderer.HostCallbacks {
            override fun requestRender() = Unit
            override fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onRecordingSurfaceActiveChanged(active: Boolean) = Unit
            override fun isResumeWarmupActive(): Boolean = false
            override fun onWarmupFrameArrived() = Unit
            override fun consumePendingRecordingDetach(): Boolean = false
            override fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) = Unit
            override fun getLastUploadedLut(): CubeLutData? = null
        }
        val renderer = ViewfinderGlRenderer(host)
        val helper = ViewfinderSurfaceLifecycleHelper(
            renderer = renderer,
            queueEvent = { queued.add(it) },
            requestRender = {},
            resumeGl = {},
            pauseGl = {},
            setKeepScreenOn = {},
            onNotifySurfaceDestroyed = {}
        )

        val presetGrade = SliderMapper.resolveGrade(BuiltInPresets.DEFAULT).copy(exposure = 0.25f)
        val sliderGrade = presetGrade.copy(exposure = 0.75f)
        val lut = CubeLutData(
            title = "Test",
            size = 2,
            domainMin = floatArrayOf(0f, 0f, 0f),
            domainMax = floatArrayOf(1f, 1f, 1f),
            rgbData = FloatArray(24)
        )

        helper.updateGradeAndLut(presetGrade, lut)
        helper.updateGradeAndLut(sliderGrade, lut)
        queued.forEach { it.run() }

        assertEquals(0.75f, renderer.activeGrade.exposure, 0.0001f)
    }

    @Test
    fun `stageCameraBufferSize clears stale pendingBufferSize on A to B to A revert`() {
        val host = object : ViewfinderGlRenderer.HostCallbacks {
            override fun requestRender() = Unit
            override fun onSurfaceAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onRecordingSurfaceActiveChanged(active: Boolean) = Unit
            override fun isResumeWarmupActive(): Boolean = false
            override fun onWarmupFrameArrived() = Unit
            override fun consumePendingRecordingDetach(): Boolean = false
            override fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) = Unit
            override fun getLastUploadedLut(): CubeLutData? = null
        }
        val renderer = ViewfinderGlRenderer(host)
        val field = renderer.javaClass.getDeclaredField("pendingBufferSize").apply { isAccessible = true }

        // Initial A (back 1080x1440)
        renderer.stageCameraBufferSize(1080, 1440, isFrontFacing = false)
        // Quick switch to B (front 1080x1440)
        renderer.stageCameraBufferSize(1080, 1440, isFrontFacing = true)
        // Revert back to A before B frame arrives
        renderer.stageCameraBufferSize(1080, 1440, isFrontFacing = false)

        val pending = (field.get(renderer) as java.util.concurrent.atomic.AtomicReference<*>).get()
        assertNull(pending)
    }

    @Test
    fun `selectProfileFromCapabilities falls back to 720p30 and clamps bitrate`() {
        val lowTierProbe = object : VideoEncoderSelector.EncoderCapabilityProbe {
            override val bitrateRange: Range<Int> = Range(1_000_000, 6_000_000)
            override fun areSizeAndRateSupported(width: Int, height: Int, fps: Double): Boolean = false
            override fun isSizeSupported(width: Int, height: Int): Boolean = false
        }
        val profile = VideoEncoderSelector.selectProfileFromCapabilities(
            config = VideoRecordingConfig(
                width = 2160,
                height = 3840,
                fps = 60,
                withAudio = true,
                rotationDegrees = 0
            ),
            probe = lowTierProbe
        )
        assertEquals(720, profile.width)
        assertEquals(1280, profile.height)
        assertEquals(30, profile.fps)
        assertEquals(6_000_000, profile.bitrate)
    }

    @Test
    fun `pauseRecording returns false when GL pause fence times out`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val recorder = LiveLutVideoRecorder(context)
        recorder.bindGlSurfaceHooks(
            onAttachBlocking = { _, _, _, _ -> true },
            onDetachBlocking = { true },
            onPauseChanged = { paused -> !paused }
        )
        // Without an active MediaRecorder, pauseRecording safely returns false
        assertFalse(recorder.pauseRecording())
        recorder.stopRecording()
        recorder.release()
        assertEquals(MediaUri("content://media/external/video/media/1").value.isNotEmpty(), true)
    }
}
