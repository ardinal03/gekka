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

/**
 * Tactile Leica / mechanical camera haptic controller leveraging Android 12+ linear X-axis
 * motor primitives (`PRIMITIVE_LOW_TICK` / `PRIMITIVE_TICK` / `PRIMITIVE_CLICK`) with graceful
 * [HapticFeedbackConstants] fallback, strictly obeying Android system haptic feedback settings
 * via `VibrationAttributes.USAGE_TOUCH` (API 33+) and `view.isHapticFeedbackEnabled`.
 */
class GekkaHaptics(
    context: Context,
    private val view: View
) {
    private val vibrator: Vibrator? = try {
        val manager = context.applicationContext
            .getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator?.takeIf { it.hasVibrator() }
    } catch (_: Throwable) {
        null
    }

    private val supportsLowTick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
    private val supportsTick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK)
    private val supportsClick: Boolean = supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK)

    fun dialTick() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null && (supportsLowTick || supportsTick)) {
            val primitive = if (supportsLowTick) {
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK
            } else {
                VibrationEffect.Composition.PRIMITIVE_TICK
            }
            vibratePrimitive(vib, primitive, scale = 0.34f)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun presetDetent() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null && supportsTick) {
            vibratePrimitive(vib, VibrationEffect.Composition.PRIMITIVE_TICK, scale = 0.42f)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun horizonSnap() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null && supportsClick) {
            vibratePrimitive(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, scale = 0.50f)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun shutterPress() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null && supportsClick) {
            vibratePrimitive(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, scale = 0.68f)
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun videoStop() {
        if (!view.isHapticFeedbackEnabled) return
        val vib = vibrator
        if (vib != null && supportsClick) {
            try {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.45f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.65f, 55)
                    .compose()
                vibrateWithTouchAttributes(vib, effect)
            } catch (_: Throwable) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
            return
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    private fun vibratePrimitive(vib: Vibrator, primitiveId: Int, scale: Float) {
        try {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(primitiveId, scale)
                .compose()
            vibrateWithTouchAttributes(vib, effect)
        } catch (_: Throwable) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun vibrateWithTouchAttributes(vib: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
            vib.vibrate(effect, attrs)
        } else {
            vib.vibrate(effect)
        }
    }

    private fun supportsPrimitive(primitiveId: Int): Boolean {
        val vib = vibrator ?: return false
        return try {
            vib.areAllPrimitivesSupported(primitiveId)
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun rememberGekkaHaptics(): GekkaHaptics {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) { GekkaHaptics(context, view) }
}
