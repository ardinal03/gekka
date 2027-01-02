package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.aex.gekka.domain.model.GekkaConstants.Storage
import timber.log.Timber
import java.io.IOException

/**
 * Single-responsibility helper extracting an upright frame from a recorded MP4
 * at the user's chosen playback timestamp and saving it cleanly into `DCIM/Gekka/`.
 */
internal class VideoFrameExtractor(
    context: Context,
    private val saver: MediaStoreSaver
) {
    private val appContext = context.applicationContext

    fun extractAndSaveFrame(videoUri: Uri, positionMs: Long): Uri? {
        if (!videoUri.isAllowedMediaScheme()) return null
        var frame: Bitmap? = null
        return try {
            appContext.contentResolver.openFileDescriptor(videoUri, "r")?.use { pfd ->
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    val safeMs = positionMs.coerceIn(0L, MAX_SAFE_POSITION_MS)
                    val timeUs = safeMs * 1_000L
                    val maxEdge = Storage.DEFAULT_DECODE_MAX_EDGE_PX
                    frame = retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        maxEdge,
                        maxEdge
                    ) ?: retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxEdge,
                        maxEdge
                    ) ?: retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxEdge,
                        maxEdge
                    )
                }
            }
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
        }
    }

    private companion object {
        private const val MAX_SAFE_POSITION_MS = (Long.MAX_VALUE / 1_000L) - 1_000L
    }
}
