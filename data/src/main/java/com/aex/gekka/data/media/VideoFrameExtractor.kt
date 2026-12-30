package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

/**
 * Single-responsibility helper extracting a full-resolution upright frame from a recorded MP4
 * at the user's chosen playback timestamp and saving it cleanly into `DCIM/Gekka/`.
 */
class VideoFrameExtractor(
    context: Context,
    private val saver: MediaStoreSaver
) {
    private val appContext = context.applicationContext

    fun extractAndSaveFrame(videoUri: Uri, positionMs: Long): Uri? {
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        return try {
            retriever.setDataSource(appContext, videoUri)
            val timeUs = (positionMs.coerceAtLeast(0L)) * 1_000L
            frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val captured = frame ?: return null
            saver.saveJpeg(
                bitmap = captured,
                presetSlug = "frame"
            )
        } catch (_: Throwable) {
            null
        } finally {
            try {
                if (frame != null && !frame.isRecycled) {
                    frame.recycle()
                }
            } catch (_: Exception) {
                // Ignore recycle error
            }
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release error
            }
        }
    }
}
