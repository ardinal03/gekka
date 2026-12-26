package com.aex.noctis.ui.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Low-power lifecycle-safe gravity/accelerometer tilt tracker for the One UI 7 style
 * Horizon Level (Waterpass) overlay.
 * - Only registers when `Grid + Level` is enabled and the screen is resumed (zero idle drain).
 * - Reports smoothed screen roll deviation in degrees relative to nearest `0° / 90° / -90° / 180°`
 *   so the horizon bar works seamlessly in both portrait and landscape handheld shooting.
 * - Returns `null` when the phone is held flat (pointing straight up/down) so the bar hides cleanly.
 */
internal class DeviceTiltTracker(
    context: Context,
    private val onTiltDegreesChanged: (Float?) -> Unit
) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var isRegistered = false
    private var smoothedDeviation: Float? = null

    fun start() {
        if (isRegistered) return
        val sm = sensorManager ?: return
        val sensor = gravitySensor ?: return
        isRegistered = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        smoothedDeviation = null
        onTiltDegreesChanged(null)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val gx = event.values.getOrNull(0) ?: return
        val gy = event.values.getOrNull(1) ?: return
        val gz = event.values.getOrNull(2) ?: return
        val planarMag = sqrt(gx * gx + gy * gy)
        val totalMag = sqrt(planarMag * planarMag + gz * gz).coerceAtLeast(0.01f)

        // Hide level when shooting flat overhead / straight up (>68° pitch)
        if (abs(gz) / totalMag > FLAT_PITCH_THRESHOLD || planarMag < 1.5f) {
            if (smoothedDeviation != null) {
                smoothedDeviation = null
                onTiltDegreesChanged(null)
            }
            return
        }

        // Compute angle in screen plane; fold to nearest 90° axis (-45°..+45°)
        val rawDeg = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
        val nearestAxis = kotlin.math.round(rawDeg / 90f) * 90f
        val deviation = (rawDeg - nearestAxis).coerceIn(-45f, 45f)

        val prev = smoothedDeviation
        val next = if (prev == null) deviation else prev + SMOOTHING_ALPHA * (deviation - prev)
        smoothedDeviation = next
        onTiltDegreesChanged(next)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val SMOOTHING_ALPHA = 0.22f
        private const val FLAT_PITCH_THRESHOLD = 0.92f
    }
}
