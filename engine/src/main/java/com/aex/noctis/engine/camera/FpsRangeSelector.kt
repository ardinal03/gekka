package com.aex.noctis.engine.camera

import android.util.Range

/**
 * Selects the optimal Camera2 `CONTROL_AE_TARGET_FPS_RANGE`:
 * - Video modes (`targetFps > 0`): locks steady 30/60fps recording cadence.
 * - Photo preview (`targetFps == null`): picks a smooth high-floor adaptive range
 *   (e.g. `30..60` on Galaxy S25 Ultra -> `24..30`/`30..30` fallback) so panning the phone
 *   indoors stays silky 30–60fps instead of dropping to choppy 10–15fps. Still JPEG captures
 *   clear `targetFpsRange` in [CaptureRequestConfigurator.applyStillCaptureParams] so night
 *   capture exposure is never restricted.
 */
internal object FpsRangeSelector {

    fun select(availableRanges: List<Range<Int>>, targetFps: Int?): Range<Int>? {
        val chosen = selectBounds(availableRanges.map { it.lower..it.upper }, targetFps) ?: return null
        return availableRanges.firstOrNull { it.lower == chosen.first && it.upper == chosen.last }
    }

    internal fun selectBounds(availableRanges: List<IntRange>, targetFps: Int?): IntRange? {
        if (availableRanges.isEmpty()) return null
        val requested = targetFps?.takeIf { it > 0 } ?: return selectPhotoPreviewBounds(availableRanges)

        // 1. Exact fixed range (e.g. 60..60 or 30..30) gives rock-steady live-LUT video cadence
        availableRanges.firstOrNull { it.first == requested && it.last == requested }?.let { return it }

        // 2. Variable range hitting exact upper target with highest lower bound (e.g. 30..60 or 24..30)
        availableRanges
            .filter { it.last == requested }
            .maxByOrNull { it.first }
            ?.let { return it }

        // 3. For 60fps requests, accept nearest high-rate fixed range >= 50fps or highest upper >= 60
        if (requested >= 60) {
            availableRanges
                .filter { it.first == it.last && it.last >= 50 }
                .minByOrNull { kotlin.math.abs(it.last - requested) }
                ?.let { return it }
            availableRanges
                .filter { it.last >= 60 }
                .maxByOrNull { it.first }
                ?.let { return it }
        }

        // 4. Graceful fallback: closest upper bound <= requested (highest lower bound wins ties)
        return availableRanges
            .filter { it.last <= requested }
            .maxWithOrNull(compareBy<IntRange> { it.last }.thenBy { it.first })
            ?: availableRanges.minByOrNull { kotlin.math.abs(it.last - requested) }
    }

    private fun selectPhotoPreviewBounds(availableRanges: List<IntRange>): IntRange? {
        // 1. Fixed 60..60 locks true 60fps silky panning (16.6ms) matching flagship stock cameras
        //    and avoids 50Hz indoor antibanding dropping adaptive ranges back down to 30fps.
        availableRanges
            .firstOrNull { it.first == 60 && it.last == 60 }
            ?.let { return it }

        // 2. Adaptive high-refresh range reaching 60fps (e.g. 30..60 or 15..60)
        availableRanges
            .filter { it.last >= 60 }
            .maxWithOrNull(compareBy<IntRange> { it.first }.thenBy { it.last })
            ?.let { return it }

        // 3. Smooth 30..30 or 24..30 floor on 30fps-capped sensors / front cameras
        availableRanges
            .filter { it.first in 24..30 && it.last >= 30 }
            .maxWithOrNull(compareBy<IntRange> { it.last }.thenBy { it.first })
            ?.let { return it }

        // 4. Highest-floor range reaching at least 30fps
        return availableRanges
            .filter { it.last >= 30 }
            .maxWithOrNull(compareBy<IntRange> { it.first }.thenBy { it.last })
    }
}
