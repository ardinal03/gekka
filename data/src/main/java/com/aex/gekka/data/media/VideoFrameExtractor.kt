package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import timber.log.Timber

/**
 * Single-responsibility helper extracting a full-resolution upright frame from a recorded MP4
 * at the user's chosen playback timestamp and saving it cleanly into `DCIM/Gekka/`.
 */
internal class VideoFrameExtractor(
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
        } catch (e: Throwable) {
            Timber.w(e, "Failed to extract video frame at %d ms", positionMs)
            null
        } finally {
            try {
                if (frame != null && !frame.isRecycled) {
                    frame.recycle()
                }
            } catch (e: Exception) {
                Timber.d(e, "Best-effort frame bitmap recycle")
            }
            try {
                retriever.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
        }
    }
}
