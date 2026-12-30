package com.aex.gekka.ui.camera

import android.content.Context
import android.view.OrientationEventListener

/**
 * Lightweight, lifecycle-safe sensor orientation tracker snapping physical device tilt to
 * `0 / 90 / 180 / 270` degrees with a 15-degree hysteresis deadband.
 * Emits the very first valid reading unconditionally (even when `0°`) so portrait orientation
 * always resets cleanly after returning from Editor or Activity recreation.
 */
internal class DeviceOrientationTracker(
    context: Context,
    private val onRotationChanged: (Int) -> Unit
) : OrientationEventListener(context.applicationContext) {

    private var lastReportedDegrees: Int = ORIENTATION_UNKNOWN

    fun reset() {
        lastReportedDegrees = ORIENTATION_UNKNOWN
    }

    override fun onOrientationChanged(orientation: Int) {
        if (orientation == ORIENTATION_UNKNOWN) return
        val snapped = if (lastReportedDegrees == ORIENTATION_UNKNOWN) {
            ((orientation + 45) / 90 * 90) % 360
        } else {
            snapWithHysteresis(orientation, lastReportedDegrees)
        }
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
