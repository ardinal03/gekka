package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.ParcelFileDescriptor
import timber.log.Timber
import java.nio.ByteBuffer

/**
 * Lossless (`< 0.5s`) MP4 video trimmer & optional audio stripper backed by [MediaExtractor] and
 * [MediaMuxer]. Preserves original 4K/60fps bitrate & orientation metadata while safely ignoring
 * vendor metadata/subtitle tracks (e.g., Samsung Stock Camera) that would crash [MediaMuxer].
 */
class VideoTrimmer(
    context: Context,
    private val saver: MediaStoreSaver
) {
    private val appContext = context.applicationContext

    fun trimToGallery(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        keepAudio: Boolean
    ): Uri? {
        val safeStartMs = startMs.coerceIn(0L, MAX_SAFE_TRIM_MS)
        val safeEndMs = endMs.coerceIn(safeStartMs + 100L, MAX_SAFE_TRIM_MS + 100L)
        val safeStartUs = safeStartMs * 1_000L
        val safeEndUs = safeEndMs * 1_000L

        val inputPfd = runCatching {
            appContext.contentResolver.openFileDescriptor(sourceUri, "r")
        }.getOrNull() ?: return null

        val rotationDegrees = readVideoRotation(inputPfd)
        val pendingUri = saver.createPendingVideoUri(presetSlug = "trim") ?: run {
            closeQuietly(inputPfd)
            return null
        }
        val outputPfd = runCatching {
            appContext.contentResolver.openFileDescriptor(pendingUri, "rw")
        }.getOrNull() ?: run {
            closeQuietly(inputPfd)
            saver.discardPendingUri(pendingUri)
            return null
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var wroteVideoSamples = 0
        return try {
            videoExtractor.setDataSource(inputPfd.fileDescriptor)
            val videoTrackIdx = findFirstSupportedTrack(videoExtractor, SUPPORTED_VIDEO_MIMES)
                ?: error("No MP4-compatible video track found.")
            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)

            // Seek video first so we know exact aligned keyframe PTS before probing audio samples
            videoExtractor.selectTrack(videoTrackIdx)
            videoExtractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val probeFirstVideoPtsUs = videoExtractor.sampleTime
            if (probeFirstVideoPtsUs < 0L) {
                error("No video samples available at trim start.")
            }

            // Only register an audio track on MediaMuxer if at least 1 audio sample falls within
            // [probeFirstVideoPtsUs..safeEndUs], preventing MPEG4Writer empty-track stop() crashes.
            val audioTrackIdx = if (keepAudio) {
                audioExtractor.setDataSource(inputPfd.fileDescriptor)
                val candidateAudio = findFirstSupportedTrack(audioExtractor, SUPPORTED_AUDIO_MIMES)
                if (candidateAudio != null &&
                    hasAudioSampleInRange(audioExtractor, candidateAudio, probeFirstVideoPtsUs, safeEndUs)
                ) {
                    candidateAudio
                } else {
                    null
                }
            } else {
                null
            }

            muxer = MediaMuxer(outputPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer.setOrientationHint(normalizeRightAngle(rotationDegrees))
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = audioTrackIdx?.let { idx ->
                muxer.addTrack(audioExtractor.getTrackFormat(idx))
            }
            muxer.start()
            muxerStarted = true

            var buffer = ByteBuffer.allocate(
                maxOf(
                    INITIAL_BUFFER_BYTES,
                    readMaxInputSize(videoFormat)
                )
            )
            val bufferInfo = MediaCodec.BufferInfo()

            // 1. Copy video samples aligned to previous keyframe; allow B-frame reorder margin past safeEndUs
            var firstVideoPtsUs = -1L
            var lastVideoPtsUs = -1L

            while (true) {
                val sampleSizeHint = videoExtractor.sampleSize
                if (sampleSizeHint > MAX_SAMPLE_BYTES) error("Video sample exceeds 32MB safety cap.")
                val needed = sampleSizeHint.toInt()
                if (needed > buffer.capacity()) {
                    buffer = ByteBuffer.allocate(needed + BUFFER_HEADROOM_BYTES)
                }
                buffer.clear()
                val readSize = videoExtractor.readSampleData(buffer, 0)
                if (readSize < 0) break

                val sampleTimeUs = videoExtractor.sampleTime
                if (sampleTimeUs < 0L) {
                    if (!videoExtractor.advance()) break
                    continue
                }
                if (sampleTimeUs > safeEndUs + BFRAME_REORDER_MARGIN_US && wroteVideoSamples > 0) break
                if (sampleTimeUs > safeEndUs && wroteVideoSamples > 0) {
                    if (!videoExtractor.advance()) break
                    continue
                }

                val rawFlags = videoExtractor.sampleFlags
                if (firstVideoPtsUs < 0L) {
                    firstVideoPtsUs = sampleTimeUs
                }
                var rebasedPts = sampleTimeUs - firstVideoPtsUs
                if (rebasedPts < 0L) {
                    rebasedPts = 0L
                }
                if (lastVideoPtsUs >= 0L && rebasedPts == lastVideoPtsUs) {
                    rebasedPts = lastVideoPtsUs + 1L
                }
                bufferInfo.offset = 0
                bufferInfo.size = readSize
                bufferInfo.presentationTimeUs = rebasedPts
                bufferInfo.flags = mapSampleFlags(rawFlags)
                muxer.writeSampleData(outVideoTrack, buffer, bufferInfo)
                lastVideoPtsUs = rebasedPts
                wroteVideoSamples++
                if (!videoExtractor.advance()) break
            }

            if (wroteVideoSamples == 0 || firstVideoPtsUs < 0L) {
                error("No video samples written during lossless trim.")
            }

            // 2. Copy audio samples aligned strictly to firstVideoPtsUs..safeEndUs
            if (audioTrackIdx != null && outAudioTrack != null) {
                audioExtractor.selectTrack(audioTrackIdx)
                audioExtractor.seekTo(firstVideoPtsUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                var lastAudioPtsUs = -1L
                while (true) {
                    val sampleSizeHint = audioExtractor.sampleSize
                    if (sampleSizeHint > MAX_SAMPLE_BYTES) error("Audio sample exceeds 32MB safety cap.")
                    val needed = sampleSizeHint.toInt()
                    if (needed > buffer.capacity()) {
                        buffer = ByteBuffer.allocate(needed + BUFFER_HEADROOM_BYTES)
                    }
                    buffer.clear()
                    val readSize = audioExtractor.readSampleData(buffer, 0)
                    if (readSize < 0) break

                    val sampleTimeUs = audioExtractor.sampleTime
                    if (sampleTimeUs < firstVideoPtsUs) {
                        if (!audioExtractor.advance()) break
                        continue
                    }
                    if (sampleTimeUs > safeEndUs) break

                    val rawFlags = audioExtractor.sampleFlags
                    var rebasedPts = sampleTimeUs - firstVideoPtsUs
                    if (lastAudioPtsUs >= 0L && rebasedPts <= lastAudioPtsUs) {
                        rebasedPts = lastAudioPtsUs + 1L
                    }
                    bufferInfo.offset = 0
                    bufferInfo.size = readSize
                    bufferInfo.presentationTimeUs = rebasedPts
                    bufferInfo.flags = mapSampleFlags(rawFlags)
                    muxer.writeSampleData(outAudioTrack, buffer, bufferInfo)
                    lastAudioPtsUs = rebasedPts
                    if (!audioExtractor.advance()) break
                }
            }

            muxer.stop()
            muxerStarted = false
            muxer.release()
            muxer = null
            closeQuietly(outputPfd)
            if (saver.commitPendingVideo(pendingUri)) pendingUri else null
        } catch (e: Throwable) {
            Timber.w(e, "Failed to trim video to gallery")
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (stopErr: Exception) {
                    Timber.d(stopErr, "Best-effort muxer stop")
                }
            }
            try {
                muxer?.release()
            } catch (releaseErr: Exception) {
                Timber.d(releaseErr, "Best-effort muxer release")
            }
            closeQuietly(outputPfd)
            saver.discardPendingUri(pendingUri)
            null
        } finally {
            try {
                videoExtractor.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort videoExtractor release")
            }
            try {
                audioExtractor.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort audioExtractor release")
            }
            closeQuietly(inputPfd)
        }
    }

    /**
     * Extracts [count] lightweight keyframe thumbnails (`<=160px`, `<120ms` total on 4K 60fps)
     * for the `VideoTrimSheet` timeline strip.
     */
    fun extractTimelineStrip(videoUri: Uri, durationMs: Long, count: Int = 8): List<Bitmap> {
        val safeCount = count.coerceIn(2, 12)
        val safeDur = durationMs.coerceIn(500L, MAX_SAFE_TRIM_MS)
        val pfd = runCatching {
            appContext.contentResolver.openFileDescriptor(videoUri, "r")
        }.getOrNull() ?: return emptyList()
        val retriever = MediaMetadataRetriever()
        val result = ArrayList<Bitmap>(safeCount)
        return try {
            retriever.setDataSource(pfd.fileDescriptor)
            for (i in 0 until safeCount) {
                val frac = if (safeCount <= 1) 0f else i.toFloat() / (safeCount - 1).toFloat()
                val timeUs = (safeDur * frac).toLong() * 1_000L
                val bmp = retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    160,
                    160
                )
                if (bmp != null) result += bmp
            }
            result
        } catch (e: Throwable) {
            Timber.w(e, "Failed to extract video timeline strip")
            result
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
            closeQuietly(pfd)
        }
    }

    private fun readVideoRotation(pfd: ParcelFileDescriptor): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(pfd.fileDescriptor)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } catch (e: Throwable) {
            Timber.d(e, "Unable to read video rotation metadata")
            0
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
        }
    }

    private fun hasAudioSampleInRange(
        extractor: MediaExtractor,
        trackIdx: Int,
        startUs: Long,
        endUs: Long
    ): Boolean = runCatching {
        extractor.selectTrack(trackIdx)
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        var hops = 0
        while (hops++ < 512) {
            val t = extractor.sampleTime
            if (t < 0L || t > endUs) return@runCatching false
            if (t >= startUs) return@runCatching true
            if (!extractor.advance()) return@runCatching false
        }
        false
    }.getOrDefault(false)

    private fun findFirstSupportedTrack(extractor: MediaExtractor, allowedMimes: Set<String>): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.lowercase() ?: continue
            if (mime in allowedMimes) return i
        }
        return null
    }

    private fun readMaxInputSize(format: MediaFormat): Int =
        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
                .getOrDefault(INITIAL_BUFFER_BYTES)
                .coerceAtLeast(INITIAL_BUFFER_BYTES)
        } else {
            INITIAL_BUFFER_BYTES
        }

    private fun mapSampleFlags(extractorFlags: Int): Int {
        var flags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }

    private fun normalizeRightAngle(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return (((mod + 45) / 90) * 90) % 360
    }

    private fun closeQuietly(pfd: ParcelFileDescriptor) {
        try {
            pfd.close()
        } catch (e: Exception) {
            Timber.d(e, "Best-effort ParcelFileDescriptor close")
        }
    }

    companion object {
        private const val INITIAL_BUFFER_BYTES = 2 * 1024 * 1024
        private const val MAX_SAMPLE_BYTES = 32L * 1024L * 1024L
        private const val BUFFER_HEADROOM_BYTES = 64 * 1024
        private const val BFRAME_REORDER_MARGIN_US = 250_000L
        private const val MAX_SAFE_TRIM_MS = (Long.MAX_VALUE / 1_000L) - 1_000L
        private val SUPPORTED_VIDEO_MIMES = setOf("video/avc", "video/hevc", "video/mp4v-es")
        private val SUPPORTED_AUDIO_MIMES = setOf("audio/mp4a-latm")
    }
}
