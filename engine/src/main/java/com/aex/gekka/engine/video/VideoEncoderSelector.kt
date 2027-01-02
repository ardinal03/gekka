package com.aex.gekka.engine.video

import android.media.MediaCodecInfo.VideoCapabilities
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Range
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import timber.log.Timber

internal data class SelectedVideoProfile(
    val width: Int,
    val height: Int,
    val fps: Int,
    val orientationHint: Int,
    val bitrate: Int
)

/**
 * Hardware AVC (`video/avc`) encoder capability prober for portrait live-LUT recording across
 * Galaxy S25 Ultra (Tier 1), Exynos/Snapdragon Galaxy Flagships (Tier 2), and Tier 3 devices.
 * - Probes and caches the primary non-alias hardware AVC encoder that `MediaRecorder.H264` uses.
 * - Gracefully steps down FPS or resolution (`1080x1920` -> `720x1280`) when a Tier 2/3 encoder
 *   caps `maxHeight` at `2160`, preventing `MediaRecorder.prepare()` failures.
 * - Normalizes right-angle MP4 `orientationHint` (`0/90/180/270`) so landscape videos play upright.
 */
internal object VideoEncoderSelector {

    internal interface EncoderCapabilityProbe {
        val bitrateRange: Range<Int>?
        fun areSizeAndRateSupported(width: Int, height: Int, fps: Double): Boolean
        fun isSizeSupported(width: Int, height: Int): Boolean
    }

    private class AndroidVideoCapabilitiesProbe(
        private val caps: VideoCapabilities
    ) : EncoderCapabilityProbe {
        override val bitrateRange: Range<Int>?
            get() = caps.bitrateRange

        override fun areSizeAndRateSupported(width: Int, height: Int, fps: Double): Boolean =
            runCatching { caps.areSizeAndRateSupported(width, height, fps) }.getOrDefault(false)

        override fun isSizeSupported(width: Int, height: Int): Boolean =
            runCatching { caps.isSizeSupported(width, height) }.getOrDefault(false)
    }

    private val cachedPrimaryAvcCaps: VideoCapabilities? by lazy { loadPrimaryHardwareAvcCapabilities() }

    /**
     * Probes the primary hardware AVC capabilities to return only video quality options genuinely
     * supported by this device's encoder. Always guarantees at least [VideoQualityOption.FHD_1080_30].
     */
    fun supportedQualityOptions(): List<VideoQualityOption> {
        val primaryCaps = cachedPrimaryAvcCaps ?: return VideoQualityOption.entries
        val probe = AndroidVideoCapabilitiesProbe(primaryCaps)

        val supported = VideoQualityOption.entries.filter { option ->
            val portraitW = minOf(option.width, option.height)
            val portraitH = maxOf(option.width, option.height)
            probe.areSizeAndRateSupported(portraitW, portraitH, option.fps.toDouble())
        }
        return supported.ifEmpty {
            listOf(VideoQualityOption.FHD_1080_30)
        }
    }

    fun selectProfile(config: VideoRecordingConfig): SelectedVideoProfile {
        val probe = cachedPrimaryAvcCaps?.let(::AndroidVideoCapabilitiesProbe)
        return selectProfileFromCapabilities(config, probe)
    }

    internal fun selectProfileFromCapabilities(
        config: VideoRecordingConfig,
        probe: EncoderCapabilityProbe?
    ): SelectedVideoProfile {
        val reqW = minOf(config.width, config.height).coerceAtLeast(360)
        val reqH = maxOf(config.width, config.height).coerceAtLeast(640)
        val reqFps = config.fps.coerceIn(24, 60)
        val orientationHint = normalizeRightAngle(config.rotationDegrees)

        if (probe == null) {
            return SelectedVideoProfile(
                width = reqW,
                height = reqH,
                fps = reqFps,
                orientationHint = orientationHint,
                bitrate = computeBitrate(reqW, reqH, reqFps, bitrateRange = null)
            )
        }

        val candidates = buildCandidates(reqW, reqH, reqFps)
        val range = probe.bitrateRange

        for ([w, h, fps] in candidates) {
            if (probe.areSizeAndRateSupported(w, h, fps.toDouble())) {
                return SelectedVideoProfile(
                    width = w,
                    height = h,
                    fps = fps,
                    orientationHint = orientationHint,
                    bitrate = computeBitrate(w, h, fps, range)
                )
            }
        }

        // Secondary check ignoring framerate bounds in case vendor caps omit exact 30.0/60.0 rate
        for ([w, h, fps] in candidates) {
            if (probe.isSizeSupported(w, h)) {
                val safeFps = minOf(fps, 30)
                return SelectedVideoProfile(
                    width = w,
                    height = h,
                    fps = safeFps,
                    orientationHint = orientationHint,
                    bitrate = computeBitrate(w, h, safeFps, range)
                )
            }
        }

        return SelectedVideoProfile(
            width = FALLBACK_WIDTH,
            height = FALLBACK_HEIGHT,
            fps = FALLBACK_FPS,
            orientationHint = orientationHint,
            bitrate = computeBitrate(FALLBACK_WIDTH, FALLBACK_HEIGHT, FALLBACK_FPS, range)
        )
    }

    internal fun computeBitrate(
        width: Int,
        height: Int,
        fps: Int,
        bitrateRange: Range<Int>? = null
    ): Int {
        val longEdge = maxOf(width, height)
        val base = when {
            longEdge >= 2160 && fps >= 60 -> 45_000_000
            longEdge >= 2160 -> 32_000_000
            longEdge >= 1920 && fps >= 60 -> 18_000_000
            longEdge >= 1920 -> 12_000_000
            else -> 8_000_000
        }
        return if (bitrateRange != null) {
            bitrateRange.clamp(base)
        } else {
            base
        }
    }

    internal fun buildCandidates(reqW: Int, reqH: Int, reqFps: Int): List<Triple<Int, Int, Int>> = buildList {
        add(Triple(reqW, reqH, reqFps))
        if (reqFps > 30) add(Triple(reqW, reqH, 30))
        if (reqW > 1080 || reqH > 1920) {
            add(Triple(1080, 1920, reqFps))
            if (reqFps > 30) add(Triple(1080, 1920, 30))
        }
        add(Triple(FALLBACK_WIDTH, FALLBACK_HEIGHT, FALLBACK_FPS))
    }.distinct()

    private fun loadPrimaryHardwareAvcCapabilities(): VideoCapabilities? = runCatching {
        val hwAvcEncoders = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            .codecInfos
            .asSequence()
            .filter { it.isEncoder && !it.isSoftwareOnly }
            .filter { info ->
                info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            }
            .toList()
        val primary = hwAvcEncoders.firstOrNull { !it.isAlias } ?: hwAvcEncoders.firstOrNull()
        primary?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities
    }.onFailure { err ->
        Timber.w(err, "Failed to query hardware AVC codec capabilities")
    }.getOrNull()

    internal fun normalizeRightAngle(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return (((mod + 45) / 90) * 90) % 360
    }

    private const val FALLBACK_WIDTH = 720
    private const val FALLBACK_HEIGHT = 1280
    private const val FALLBACK_FPS = 30
}
