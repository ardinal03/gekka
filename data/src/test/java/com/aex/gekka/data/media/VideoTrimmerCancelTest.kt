package com.aex.gekka.data.media

import android.content.Context
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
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
}
