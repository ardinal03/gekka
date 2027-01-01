package com.aex.gekka.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import timber.log.Timber

/**
 * Tactile Leica / mechanical camera haptic controller:
 * - Tier 1 (S25 Ultra / X-axis linear motor flagships): Android 12+ composition primitives
 *   (`PRIMITIVE_LOW_TICK` / `PRIMITIVE_TICK` / `PRIMITIVE_CLICK`).
 * - Tier 2 (Galaxy A-series / ERM motor devices where `supportedPrimitives` is empty or `[NOOP]`
 *   and One UI ignores `HapticFeedbackConstants.CONFIRM`/`CLOCK_TICK`): crisp calibrated
 *   `VibrationEffect.createOneShot` / `createWaveform` pulses routed via `VibrationAttributes.USAGE_TOUCH`.
 * - Strictly obeys Android system haptic settings via `USAGE_TOUCH` and `view.isHapticFeedbackEnabled`.
 */
class GekkaHaptics(
    context: Context,
    private val view: View
) {
    private val vibrator: Vibrator? = try {
        val manager = context.applicationContext
            .getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator?.takeIf { it.hasVibrator() }
    } catch (e: Throwable) {
        Timber.d(e, "VibratorManager unavailable")
        null
    }

    private val hasAmplitudeControl: Boolean = try {
        vibrator?.hasAmplitudeControl() == true
    } catch (e: Throwable) {
        Timber.d(e, "Unable to query vibrator amplitude control")
        false
    }

    private val supportsLowTick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
    private val supportsTick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK)
    private val supportsClick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK)

    fun dialTick() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null) {
            if (supportsLowTick || supportsTick) {
                val primitive = if (supportsLowTick) {
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                }
                vibratePrimitive(vib, primitive, scale = 0.34f)
                return
            }
            vibrateOneShot(vib, durationMs = 12L, amplitude = 96)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun presetDetent() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null) {
            if (supportsTick) {
                vibratePrimitive(vib, VibrationEffect.Composition.PRIMITIVE_TICK, scale = 0.42f)
                return
            }
            vibrateOneShot(vib, durationMs = 16L, amplitude = 128)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun horizonSnap() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null) {
            if (supportsClick) {
                vibratePrimitive(
                    vib = vib,
                    primitiveId = VibrationEffect.Composition.PRIMITIVE_CLICK,
                    scale = 0.85f,
                    usage = HARDWARE_USAGE
                )
                return
            }
            vibrateOneShot(vib, durationMs = 45L, amplitude = 255, usage = HARDWARE_USAGE)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun shutterPress() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null) {
            if (supportsClick) {
                vibratePrimitive(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, scale = 0.68f)
                return
            }
            vibrateOneShot(vib, durationMs = 24L, amplitude = 192)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun videoStop() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null) {
            if (supportsClick) {
                try {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.45f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.65f, 55)
                        .compose()
                    vibrateWithTouchAttributes(vib, effect)
                    return
                } catch (e: Throwable) {
                    Timber.d(e, "Composition haptic failed, falling back to waveform")
                }
            }
            try {
                val effect = VibrationEffect.createWaveform(longArrayOf(0L, 18L, 45L, 28L), -1)
                vibrateWithTouchAttributes(vib, effect)
                return
            } catch (e: Throwable) {
                Timber.d(e, "Waveform haptic failed, falling back to view feedback")
            }
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    private fun vibrateOneShot(
        vib: Vibrator,
        durationMs: Long,
        amplitude: Int,
        usage: Int = TOUCH_USAGE
    ) {
        try {
            val resolvedAmplitude = if (hasAmplitudeControl) {
                amplitude.coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            val effect = VibrationEffect.createOneShot(durationMs, resolvedAmplitude)
            vibrateWithUsage(vib, effect, usage)
        } catch (e: Throwable) {
            Timber.d(e, "OneShot haptic failed")
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun vibratePrimitive(
        vib: Vibrator,
        primitiveId: Int,
        scale: Float,
        usage: Int = TOUCH_USAGE
    ) {
        try {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(primitiveId, scale)
                .compose()
            vibrateWithUsage(vib, effect, usage)
        } catch (e: Throwable) {
            Timber.d(e, "Primitive haptic failed, falling back to one-shot")
            vibrateOneShot(vib, durationMs = 18L, amplitude = 140, usage = usage)
        }
    }

    private fun vibrateWithTouchAttributes(vib: Vibrator, effect: VibrationEffect) {
        vibrateWithUsage(vib, effect, TOUCH_USAGE)
    }

    private fun vibrateWithUsage(vib: Vibrator, effect: VibrationEffect, usage: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.createForUsage(usage)
            vib.vibrate(effect, attrs)
        } else {
            vib.vibrate(effect)
        }
    }

    private fun supportsPrimitive(primitiveId: Int): Boolean {
        val vib = vibrator ?: return false
        return try {
            vib.areAllPrimitivesSupported(primitiveId)
        } catch (e: Throwable) {
            Timber.d(e, "Primitive support query failed")
            false
        }
    }

    companion object {
        private val TOUCH_USAGE: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                VibrationAttributes.USAGE_TOUCH
            } else {
                0
            }

        private val HARDWARE_USAGE: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                VibrationAttributes.USAGE_HARDWARE_FEEDBACK
            } else {
                0
            }
    }
}

@Composable
fun rememberGekkaHaptics(): GekkaHaptics {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) { GekkaHaptics(context, view) }
}
