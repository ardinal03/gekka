package com.aex.gekka.data.media

import android.content.Context
import android.os.Looper
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.VideoTrimRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoTrimmerCancelTest {

    @Test
    fun `dispatchCancelOnMain posts transformer cancel to main looper from background thread`() = kotlinx.coroutines.test.runTest {
        val ranOnMain = AtomicBoolean(false)
        val context: Context = RuntimeEnvironment.getApplication()
        val trimmer = VideoTrimmer(context, MediaStoreSaver(context.contentResolver))
        assertTrue(trimmer.toString().isNotEmpty())

        withContext(Dispatchers.Default) {
            VideoTrimmer.dispatchCancelOnMain(
                dispatcher = { block ->
                    android.os.Handler(Looper.getMainLooper()).post(block)
                },
                cancelAction = {
                    ranOnMain.set(Looper.myLooper() == Looper.getMainLooper())
                }
            )
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(ranOnMain.get())
    }

    @Test
    fun `cleanupStaleTempFiles deletes old gekka_trim mp4 files and keeps fresh ones`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val stale = File(context.cacheDir, "gekka_trim_stale.mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            setLastModified(System.currentTimeMillis() - 3_600_000L)
        }
        val fresh = File(context.cacheDir, "gekka_trim_fresh.mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            val trimmer = VideoTrimmer(context, MediaStoreSaver(context.contentResolver))
            trimmer.cleanupStaleTempFiles(olderThanMs = 60_000L)
            assertFalse(stale.exists())
            assertTrue(fresh.exists())
        } finally {
            stale.delete()
            fresh.delete()
        }
    }

    @Test
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun `VideoEffectFactory and VideoTrimRequest carry resolved shader grade`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val effect = object : androidx.media3.common.Effect {}
        val factory = VideoEffectFactory { _, _ -> effect }
        val grade = ResolvedShaderGrade(
            intensity = 0.8f,
            exposure = 0f,
            contrast = 0f,
            highlights = 0f,
            shadows = 0f,
            warmth = 0f,
            tint = 0f,
            saturation = 0f,
            vibrance = 0f,
            clarity = 0f,
            grain = 0f,
            halation = 0f,
            vignette = 0f,
            fadeBlack = 0f
        )
        val request = VideoTrimRequest(
            sourceUri = MediaUri("content://media/external/video/media/1"),
            startMs = 0L,
            endMs = 2_000L,
            totalDurationMs = 5_000L,
            keepAudio = true,
            grade = grade
        )
        assertEquals(effect, factory.create(grade, null))
        assertNotNull(request.grade)
        val trimmer = VideoTrimmer(
            context = context,
            saver = MediaStoreSaver(context.contentResolver),
            videoEffectFactory = factory
        )
        assertTrue(trimmer.toString().isNotEmpty())
    }
}
