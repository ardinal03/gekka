package com.aex.gekka.engine.video

import android.content.Context
import android.content.ContextWrapper
import app.cash.turbine.test
import com.aex.gekka.domain.model.VideoRecordingState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LiveLutVideoRecorderStateTest {

    @Test
    fun `recordingState starts Idle and stopRecording or release while Idle are safe`() = runTest {
        val fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSystemService(name: String): Any? = null
        }
        val recorder = LiveLutVideoRecorder(fakeContext)

        recorder.recordingState.test {
            assertEquals(VideoRecordingState.Idle, awaitItem())
            val [uri, stoppedCleanly] = recorder.stopRecording()
            assertNull(uri)
            assertFalse(stoppedCleanly)
            recorder.release()
            recorder.release()
            assertFalse(recorder.pauseRecording())
            assertFalse(recorder.resumeRecording())
            val [postReleaseUri, postReleaseClean] = recorder.stopRecording()
            assertNull(postReleaseUri)
            assertFalse(postReleaseClean)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
