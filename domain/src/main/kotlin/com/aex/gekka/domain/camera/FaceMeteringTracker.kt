package com.aex.gekka.domain.camera

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure JVM sensor-space rectangle (`left..right`, `top..bottom`) representing either the active
 * sensor array or a detected face metering region.
 */
data class SensorRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Float get() = width.toFloat() * height.toFloat()
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * Action emitted by [FaceMeteringTracker.evaluate] telling the Camera2 engine whether to keep
 * its current repeating request untouched, apply a smoothed face AE/AF region, or release back
 * to automatic matrix metering.
 */
sealed interface FaceMeteringUpdate {
    data object NoChange : FaceMeteringUpdate
    data class ApplyRegion(val region: SensorRegion) : FaceMeteringUpdate
    data object ClearRegion : FaceMeteringUpdate
}

/**
 * Invisible, pump-free Auto Face-Priority Metering tracker (Backlight Face Rescue):
 * - Filters out tiny noise detections (<1.5% sensor area) and full-frame faces (>65%).
 * - Waits [dwellMs] (400ms) before engaging and holds for [graceHoldMs] (800ms) after face loss.
 * - Applies spatial deadband (>=6% shift or >=15% size change) and [minUpdateIntervalMs] (<=1.5Hz)
 *   so Camera2 repeating requests transition smoothly without exposure pumping.
 */
class FaceMeteringTracker(
    private val dwellMs: Long = 400L,
    private val graceHoldMs: Long = 800L,
    private val minUpdateIntervalMs: Long = 667L,
    private val minAreaRatio: Float = 0.015f,
    private val maxAreaRatio: Float = 0.65f,
    private val centerDeadbandRatio: Float = 0.06f,
    private val sizeDeadbandRatio: Float = 0.15f,
    private val boxPaddingRatio: Float = 0.15f
) {
    private var firstValidSeenMs: Long? = null
    private var lastValidSeenMs: Long? = null
    private var lastEmitMs: Long = Long.MIN_VALUE
    private var activeRegion: SensorRegion? = null

    @Synchronized
    fun evaluate(
        detectedFaces: List<SensorRegion>,
        sensorArray: SensorRegion,
        nowMs: Long
    ): FaceMeteringUpdate {
        val sensorArea = sensorArray.area
        if (sensorArea <= 0f || sensorArray.width <= 0 || sensorArray.height <= 0) {
            return clearIfActive()
        }

        val bestFace = detectedFaces
            .asSequence()
            .filter { it.width > 0 && it.height > 0 }
            .maxByOrNull { it.area }

        val validFace = bestFace?.takeIf { face ->
            val ratio = face.area / sensorArea
            ratio in minAreaRatio..maxAreaRatio
        }

        if (validFace == null) {
            firstValidSeenMs = null
            val lastSeen = lastValidSeenMs
            if (activeRegion != null && (lastSeen == null || nowMs - lastSeen >= graceHoldMs)) {
                activeRegion = null
                lastValidSeenMs = null
                lastEmitMs = nowMs
                return FaceMeteringUpdate.ClearRegion
            }
            return FaceMeteringUpdate.NoChange
        }

        lastValidSeenMs = nowMs
        val padded = padAndClamp(validFace, sensorArray)

        val currentActive = activeRegion
        if (currentActive == null) {
            val firstSeen = firstValidSeenMs
            if (firstSeen == null || nowMs < firstSeen) {
                firstValidSeenMs = nowMs
                return FaceMeteringUpdate.NoChange
            }
            if (nowMs - firstSeen < dwellMs) {
                return FaceMeteringUpdate.NoChange
            }
            activeRegion = padded
            lastEmitMs = nowMs
            return FaceMeteringUpdate.ApplyRegion(padded)
        }

        if (lastEmitMs != Long.MIN_VALUE) {
            if (nowMs < lastEmitMs) {
                lastEmitMs = nowMs
                return FaceMeteringUpdate.NoChange
            }
            if (nowMs - lastEmitMs < minUpdateIntervalMs) {
                return FaceMeteringUpdate.NoChange
            }
        }

        val dxRatio = abs(padded.centerX - currentActive.centerX) / sensorArray.width.toFloat()
        val dyRatio = abs(padded.centerY - currentActive.centerY) / sensorArray.height.toFloat()
        val dwRatio = abs(padded.width - currentActive.width) / currentActive.width.coerceAtLeast(1).toFloat()
        val dhRatio = abs(padded.height - currentActive.height) / currentActive.height.coerceAtLeast(1).toFloat()

        return if (
            dxRatio >= centerDeadbandRatio ||
            dyRatio >= centerDeadbandRatio ||
            dwRatio >= sizeDeadbandRatio ||
            dhRatio >= sizeDeadbandRatio
        ) {
            activeRegion = padded
            lastEmitMs = nowMs
            FaceMeteringUpdate.ApplyRegion(padded)
        } else {
            FaceMeteringUpdate.NoChange
        }
    }

    @Synchronized
    fun reset(): Boolean {
        val wasActive = activeRegion != null
        firstValidSeenMs = null
        lastValidSeenMs = null
        lastEmitMs = Long.MIN_VALUE
        activeRegion = null
        return wasActive
    }

    private fun clearIfActive(): FaceMeteringUpdate {
        return if (reset()) FaceMeteringUpdate.ClearRegion else FaceMeteringUpdate.NoChange
    }

    private fun padAndClamp(face: SensorRegion, sensor: SensorRegion): SensorRegion {
        val padX = (face.width * boxPaddingRatio).roundToInt()
        val padY = (face.height * boxPaddingRatio).roundToInt()
        val left = (face.left - padX).coerceIn(sensor.left, sensor.right - 1)
        val top = (face.top - padY).coerceIn(sensor.top, sensor.bottom - 1)
        val right = (face.right + padX).coerceIn(left + 1, sensor.right)
        val bottom = (face.bottom + padY).coerceIn(top + 1, sensor.bottom)
        return SensorRegion(left, top, right, bottom)
    }
}
