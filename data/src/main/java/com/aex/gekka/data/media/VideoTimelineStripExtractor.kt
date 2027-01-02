package com.aex.gekka.data.media

import android.content.ContentResolver
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException

/**
 * Extracts lightweight keyframe thumbnails (`<=160px`) for the `VideoTrimSheet` timeline strip.
 */
internal class VideoTimelineStripExtractor(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun extract(
        videoUri: Uri,
        durationMs: Long,
        count: Int = 8
    ): List<Bitmap> = withContext(ioDispatcher) {
        if (!videoUri.isAllowedMediaScheme()) return@withContext emptyList()
        val safeCount = count.coerceIn(2, 12)
        val safeDur = durationMs.coerceIn(500L, MAX_SAFE_TRIM_MS)
        val pfd = try {
            contentResolver.openFileDescriptor(videoUri, "r")
        } catch (e: IOException) {
            Timber.w(e, "IO failure opening video for timeline strip")
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure opening video for timeline strip")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid URI opening video for timeline strip")
            null
        } ?: return@withContext emptyList()

        val result = ArrayList<Bitmap>(safeCount)
        pfd.use { descriptor ->
            try {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(descriptor.fileDescriptor)
                    for (i in 0 until safeCount) {
                        val frac = i.toDouble() / (safeCount - 1).toDouble()
                        val timeMs = (safeDur.toDouble() * frac).toLong().coerceIn(0L, MAX_SAFE_TRIM_MS)
                        val timeUs = timeMs * 1_000L
                        val bmp = retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            THUMB_EDGE_PX,
                            THUMB_EDGE_PX
                        )
                        if (bmp != null) result += bmp
                    }
                }
            } catch (e: IOException) {
                Timber.w(e, "IO failure extracting video timeline strip")
            } catch (e: IllegalArgumentException) {
                Timber.w(e, "Invalid argument extracting video timeline strip")
            } catch (e: IllegalStateException) {
                Timber.w(e, "Illegal state extracting video timeline strip")
            } catch (e: OutOfMemoryError) {
                Timber.w(e, "Out of memory extracting video timeline strip")
            }
        }
        result
    }

    private companion object {
        private const val THUMB_EDGE_PX = 160
        private const val MAX_SAFE_TRIM_MS = (Long.MAX_VALUE / 1_000L) - 1_000L
    }
}
