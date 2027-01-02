package com.aex.gekka.engine.video

import android.media.MediaCodecList
import android.media.MediaFormat
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import timber.log.Timber

internal data class SelectedVideoProfile(
    val width: Int,
    val height: Int,
    val fps: Int,
    val orientationHint: Int
)

/**
 * Hardware AVC (`video/avc`) encoder capability prober for portrait live-LUT recording across
 * Galaxy S25 Ultra (Tier 1), Exynos/Snapdragon Galaxy Flagships (Tier 2), and Tier 3 devices.
 * - Keeps native `2160x3840` on encoders that support portrait 4K (e.g., Adreno 830 / S25 Ultra).
 * - Gracefully steps down FPS or resolution (`1080x1920` -> `720x1280`) when a Tier 2/3 encoder
 *   caps `maxHeight` at `2160`, preventing `MediaRecorder.prepare()` failures.
 * - Normalizes right-angle MP4 `orientationHint` (`0/90/180/270`) so landscape videos play upright.
 */
internal object VideoEncoderSelector {

    /**
     * Probes hardware AVC capabilities to return only video quality options genuinely supported
     * by this device's encoder (e.g., all 4 on S25 Ultra; omitting `UHD_4K_60` on Galaxy A73 5G).
     * Always guarantees at least [VideoQualityOption.FHD_1080_30].
     */
    fun supportedQualityOptions(): List<VideoQualityOption> {
        val hardwareCaps = loadHardwareAvcCapabilities()
        if (hardwareCaps.isEmpty()) return VideoQualityOption.entries

        val supported = VideoQualityOption.entries.filter { option ->
            val portraitW = minOf(option.width, option.height)
            val portraitH = maxOf(option.width, option.height)
            hardwareCaps.any { caps ->
                runCatching {
                    caps.areSizeAndRateSupported(portraitW, portraitH, option.fps.toDouble())
                }.getOrDefault(false)
            }
        }
        return supported.ifEmpty {
            listOf(VideoQualityOption.FHD_1080_30)
        }
    }

    fun selectProfile(config: VideoRecordingConfig): SelectedVideoProfile {
        val reqW = minOf(config.width, config.height).coerceAtLeast(360)
        val reqH = maxOf(config.width, config.height).coerceAtLeast(640)
        val reqFps = config.fps.coerceIn(24, 60)
        val orientationHint = normalizeRightAngle(config.rotationDegrees)

        val candidates = buildCandidates(reqW, reqH, reqFps)

        val hardwareCaps = loadHardwareAvcCapabilities()
        if (hardwareCaps.isEmpty()) {
            return SelectedVideoProfile(reqW, reqH, reqFps, orientationHint)
        }

        for ([w, h, fps] in candidates) {
            val supported = hardwareCaps.any { caps ->
                runCatching {
                    caps.areSizeAndRateSupported(w, h, fps.toDouble())
                }.getOrDefault(false)
            }
            if (supported) {
                return SelectedVideoProfile(w, h, fps, orientationHint)
            }
        }

        // Secondary check ignoring framerate bounds in case vendor caps omit exact 30.0/60.0 rate
        for ([w, h, fps] in candidates) {
            val sizeSupported = hardwareCaps.any { caps ->
                runCatching { caps.isSizeSupported(w, h) }.getOrDefault(false)
            }
            if (sizeSupported) {
                return SelectedVideoProfile(w, h, minOf(fps, 30), orientationHint)
            }
        }

        return SelectedVideoProfile(reqW, reqH, reqFps, orientationHint)
    }

    internal fun buildCandidates(reqW: Int, reqH: Int, reqFps: Int): List<Triple<Int, Int, Int>> = buildList {
        add(Triple(reqW, reqH, reqFps))
        if (reqFps > 30) add(Triple(reqW, reqH, 30))
        if (reqW > 1080 || reqH > 1920) {
            add(Triple(1080, 1920, reqFps))
            if (reqFps > 30) add(Triple(1080, 1920, 30))
        }
        add(Triple(720, 1280, 30))
    }.distinct()

    private fun loadHardwareAvcCapabilities() = runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS)
            .codecInfos
            .asSequence()
            .filter { it.isEncoder && !it.isSoftwareOnly }
            .filter { info -> info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) } }
            .mapNotNull { info ->
                runCatching {
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                }.getOrNull()
            }
            .toList()
    }.onFailure { err ->
        Timber.w(err, "Failed to query hardware AVC codec capabilities")
    }.getOrDefault(emptyList())

    internal fun normalizeRightAngle(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return (((mod + 45) / 90) * 90) % 360
    }
}
