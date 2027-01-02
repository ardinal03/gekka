package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import timber.log.Timber
import java.io.IOException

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
        } catch (e: IOException) {
            Timber.w(e, "IO failure extracting video frame at %d ms", positionMs)
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure extracting video frame at %d ms", positionMs)
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument extracting video frame at %d ms", positionMs)
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state extracting video frame at %d ms", positionMs)
            null
        } catch (e: OutOfMemoryError) {
            Timber.w(e, "Out of memory extracting video frame at %d ms", positionMs)
            null
        } finally {
            if (frame != null && !frame.isRecycled) {
                frame.recycle()
            }
            try {
                retriever.release()
            } catch (e: IOException) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
        }
    }
}
