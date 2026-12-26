package com.aex.noctis.ui.theme

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlin.math.abs

/**
 * Reusable Noctis Warm-Amber slider built on Material 3's modern [SliderState] API.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoctisSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val state = remember(valueRange) {
        SliderState(clamped, 0, valueRange)
    }
    LaunchedEffect(clamped, state) {
        if (abs(state.value - clamped) > 1e-4f) {
            state.value = clamped
        }
    }
    Slider(
        state = state,
        onValueChange = { next ->
            state.value = next
            onValueChange(next)
        },
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = NoctisColors.AccentAmber,
            activeTrackColor = NoctisColors.AccentAmber,
            inactiveTrackColor = NoctisColors.DividerSubtle
        )
    )
}
