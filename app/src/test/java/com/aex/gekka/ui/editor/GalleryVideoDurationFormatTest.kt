package com.aex.gekka.ui.editor

import com.aex.gekka.ui.editor.components.formatVideoDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryVideoDurationFormatTest {

    @Test
    fun `formatVideoDuration formats zero, negative, sub-minute, multi-minute, and hour-plus clips`() {
        assertEquals("0:00", formatVideoDuration(-500L))
        assertEquals("0:00", formatVideoDuration(0L))
        assertEquals("0:01", formatVideoDuration(600L))
        assertEquals("0:45", formatVideoDuration(45_000L))
        assertEquals("2:05", formatVideoDuration(125_000L))
        assertEquals("61:00", formatVideoDuration(3_660_000L))
    }
}
