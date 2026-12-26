package com.aex.noctis.ui.camera

import android.content.Context
import android.view.OrientationEventListener

/**
 * Lightweight, lifecycle-safe sensor orientation tracker snapping physical device tilt to
 * `0 / 90 / 180 / 270` degrees with a 15-degree hysteresis deadband so portrait & landscape
 * photos always save upright without jitter near 45-degree diagonals.
 */
internal class DeviceOrientationTracker(
    context: Context,
    private val onRotationChanged: (Int) -> Unit
) : OrientationEventListener(context.applicationContext) {

    private var lastReportedDegrees: Int = 0

    override fun onOrientationChanged(orientation: Int) {
        if (orientation == ORIENTATION_UNKNOWN) return
        val snapped = snapWithHysteresis(orientation, lastReportedDegrees)
        if (snapped != lastReportedDegrees) {
            lastReportedDegrees = snapped
            onRotationChanged(snapped)
        }
    }

    private fun snapWithHysteresis(rawDegrees: Int, current: Int): Int {
        val diff = ((rawDegrees - current + 540) % 360) - 180
        if (kotlin.math.abs(diff) < 45 + HYSTERESIS_DEGREES) return current
        return ((rawDegrees + 45) / 90 * 90) % 360
    }

    companion object {
        private const val HYSTERESIS_DEGREES = 15
    }
}
