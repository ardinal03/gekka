package com.aex.gekka.ui

import android.graphics.Bitmap
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.ui.editor.components.GalleryVideoPlayerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraAndEditorUiTest {

    @Test
    fun `GalleryVideoPlayerController setScrubbingMode and release are safe when unattached`() {
        val controller = GalleryVideoPlayerController()
        controller.setScrubbingMode(true)
        controller.setScrubbingMode(false)
        controller.setMuted(false)
        controller.pause()
        controller.resume(muted = true)
        assertNull(controller.currentPositionOrNull())
        assertNull(controller.durationOrNull())
        controller.release()
    }

    @Test
    fun `recycled bitmap guard filters out recycled bitmaps cleanly`() {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        assertNotNull(bmp.takeUnless { it.isRecycled })
        bmp.recycle()
        assertTrue(bmp.isRecycled)
        assertNull(bmp.takeUnless { it.isRecycled })
    }

    @Test
    fun `VideoTrimRequest preserves grade and keepAudio for Media3 GlEffect parity`() {
        val grade = ResolvedShaderGrade(
            intensity = 0.75f,
            exposure = 0f,
            contrast = 0f,
            highlights = 0f,
            shadows = 0f,
            warmth = 0f,
            tint = 0f,
            saturation = 0f,
            vibrance = 0f,
            clarity = 0f,
            grain = 0.2f,
            halation = 0f,
            vignette = 0f,
            fadeBlack = 0f
        )
        val request = VideoTrimRequest(
            sourceUri = MediaUri("content://media/external/video/media/42"),
            startMs = 500L,
            endMs = 2_500L,
            totalDurationMs = 5_000L,
            keepAudio = false,
            grade = grade
        )
        assertEquals(grade, request.grade)
        assertEquals(false, request.keepAudio)
    }
}
