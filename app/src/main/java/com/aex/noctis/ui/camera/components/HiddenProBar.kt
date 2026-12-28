package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.camera.WhiteBalanceKelvinMapper
import com.aex.noctis.domain.model.ProOverrides
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisExpressiveSlider
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ProControlTab {
    ISO, SHUTTER, FOCUS, WB
}

/**
 * Dark Leica Hardware Manual Pro Bar (strictly hidden unless `Mode Pro` is enabled):
 * - Symmetrical 4-column `ISO · SS · MF · WB` strip (no trailing `×`, toggled via `⊞` or Settings).
 * - Smoothly expands a borderless 120Hz `NoctisExpressiveSlider` + fixed right `Auto` reset slot.
 * - Hoists [activeTab] so outside viewfinder taps cleanly close the slider instead of focusing.
 */
@Composable
fun HiddenProBar(
    overrides: ProOverrides,
    activeTab: ProControlTab?,
    isoRange: IntRange,
    shutterRangeNanos: LongRange,
    maxFocusDiopters: Float,
    onSelectTab: (ProControlTab?) -> Unit,
    onUpdateOverrides: ((ProOverrides) -> ProOverrides) -> Unit
) {
    val autoLabel = stringResource(R.string.pro_value_auto)
    var lastActiveTab by remember { mutableStateOf(ProControlTab.ISO) }
    if (activeTab != null) {
        lastActiveTab = activeTab
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = activeTab != null,
            enter = fadeIn(tween(150)) + expandVertically(),
            exit = fadeOut(tween(110)) + shrinkVertically()
        ) {
            ProControlSliderStrip(
                tab = lastActiveTab,
                overrides = overrides,
                isoRange = isoRange,
                shutterRangeNanos = shutterRangeNanos,
                maxFocusDiopters = maxFocusDiopters,
                onUpdateOverrides = onUpdateOverrides
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProColumnTab(
                label = stringResource(R.string.pro_label_iso),
                value = overrides.iso?.toString() ?: autoLabel,
                selected = activeTab == ProControlTab.ISO,
                isManual = overrides.iso != null,
                onClick = { onSelectTab(if (activeTab == ProControlTab.ISO) null else ProControlTab.ISO) },
                modifier = Modifier.weight(1f)
            )
            ProColumnTab(
                label = stringResource(R.string.pro_label_shutter),
                value = overrides.shutterTimeNanos?.let(::formatShutter) ?: autoLabel,
                selected = activeTab == ProControlTab.SHUTTER,
                isManual = overrides.shutterTimeNanos != null,
                onClick = { onSelectTab(if (activeTab == ProControlTab.SHUTTER) null else ProControlTab.SHUTTER) },
                modifier = Modifier.weight(1f)
            )
            ProColumnTab(
                label = stringResource(R.string.pro_label_focus),
                value = overrides.manualFocusDiopters?.let { String.format(Locale.US, "%.1f", it) } ?: autoLabel,
                selected = activeTab == ProControlTab.FOCUS,
                isManual = overrides.manualFocusDiopters != null,
                onClick = { onSelectTab(if (activeTab == ProControlTab.FOCUS) null else ProControlTab.FOCUS) },
                modifier = Modifier.weight(1f)
            )
            ProColumnTab(
                label = stringResource(R.string.pro_label_wb),
                value = overrides.whiteBalanceKelvin?.let { "${it}K" } ?: autoLabel,
                selected = activeTab == ProControlTab.WB,
                isManual = overrides.whiteBalanceKelvin != null,
                onClick = { onSelectTab(if (activeTab == ProControlTab.WB) null else ProControlTab.WB) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProColumnTab(
    label: String,
    value: String,
    selected: Boolean,
    isManual: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "pro_tab_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(160),
        label = "pro_tab_bg"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected || isManual) {
            NoctisColors.TextPrimary.copy(alpha = 0.88f)
        } else {
            NoctisColors.TextSecondary.copy(alpha = 0.68f)
        },
        animationSpec = tween(160),
        label = "pro_tab_label"
    )
    val valueColor by animateColorAsState(
        targetValue = if (selected || isManual) {
            NoctisColors.AccentAmber
        } else {
            NoctisColors.TextSecondary.copy(alpha = 0.56f)
        },
        animationSpec = tween(160),
        label = "pro_tab_value"
    )
    val ledWidth by animateDpAsState(
        targetValue = when {
            selected -> 16.dp
            isManual -> 5.dp
            else -> 0.dp
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "pro_tab_led"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected || isManual) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(ledWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(NoctisColors.AccentAmber)
        )
    }
}

@Composable
private fun ProControlSliderStrip(
    tab: ProControlTab,
    overrides: ProOverrides,
    isoRange: IntRange,
    shutterRangeNanos: LongRange,
    maxFocusDiopters: Float,
    onUpdateOverrides: ((ProOverrides) -> ProOverrides) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isManual = when (tab) {
        ProControlTab.ISO -> overrides.iso != null
        ProControlTab.SHUTTER -> overrides.shutterTimeNanos != null
        ProControlTab.FOCUS -> overrides.manualFocusDiopters != null
        ProControlTab.WB -> overrides.whiteBalanceKelvin != null
    }

    val sliderRange: ClosedFloatingPointRange<Float>
    val committedValue: Float
    when (tab) {
        ProControlTab.ISO -> {
            val minIso = isoRange.first.coerceAtLeast(50).toFloat()
            val maxIso = isoRange.last.coerceAtLeast(isoRange.first + 100).toFloat()
            sliderRange = minIso..maxIso
            committedValue = (overrides.iso ?: 200).toFloat().coerceIn(minIso, maxIso)
        }
        ProControlTab.SHUTTER -> {
            val minLog = ln(shutterRangeNanos.first.coerceAtLeast(100_000L).toDouble()).toFloat()
            val maxLog = ln(shutterRangeNanos.last.coerceAtLeast(shutterRangeNanos.first + 1L).toDouble()).toFloat()
            sliderRange = minLog..maxLog
            committedValue = ln((overrides.shutterTimeNanos ?: 8_000_000L).toDouble()).toFloat().coerceIn(minLog, maxLog)
        }
        ProControlTab.FOCUS -> {
            sliderRange = 0f..maxFocusDiopters.coerceAtLeast(1f)
            committedValue = (overrides.manualFocusDiopters ?: 0f).coerceIn(sliderRange.start, sliderRange.endInclusive)
        }
        ProControlTab.WB -> {
            val minK = WhiteBalanceKelvinMapper.MIN_KELVIN.toFloat()
            val maxK = WhiteBalanceKelvinMapper.MAX_KELVIN.toFloat()
            sliderRange = minK..maxK
            committedValue = (overrides.whiteBalanceKelvin ?: 5200).toFloat().coerceIn(minK, maxK)
        }
    }

    var visualValue by remember(tab) { mutableFloatStateOf(committedValue) }
    val snapTolerance = when (tab) {
        ProControlTab.ISO -> 30f
        ProControlTab.WB -> 60f
        else -> 0.05f
    }
    LaunchedEffect(tab, committedValue, isManual) {
        if (!isManual || abs(visualValue - committedValue) > snapTolerance) {
            visualValue = committedValue
        }
    }

    val resetAlpha by animateFloatAsState(
        targetValue = if (isManual) 1f else 0f,
        animationSpec = tween(160),
        label = "pro_reset_alpha"
    )
    val resetScale by animateFloatAsState(
        targetValue = if (isManual) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "pro_reset_scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NoctisExpressiveSlider(
            value = visualValue,
            onValueChange = { next ->
                visualValue = next
                when (tab) {
                    ProControlTab.ISO -> {
                        val snapped = ((next / 50f).roundToInt() * 50).coerceIn(isoRange.first, isoRange.last)
                        onUpdateOverrides { it.copy(iso = snapped) }
                    }
                    ProControlTab.SHUTTER -> {
                        val nanos = exp(next.toDouble()).toLong()
                            .coerceIn(shutterRangeNanos.first, shutterRangeNanos.last)
                        onUpdateOverrides { it.copy(shutterTimeNanos = nanos) }
                    }
                    ProControlTab.FOCUS -> {
                        onUpdateOverrides { it.copy(manualFocusDiopters = next) }
                    }
                    ProControlTab.WB -> {
                        val snapped = ((next / 100f).roundToInt() * 100)
                            .coerceIn(WhiteBalanceKelvinMapper.MIN_KELVIN, WhiteBalanceKelvinMapper.MAX_KELVIN)
                        onUpdateOverrides { it.copy(whiteBalanceKelvin = snapped) }
                    }
                }
            },
            valueRange = sliderRange,
            showValueLabel = false,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    alpha = resetAlpha
                    scaleX = resetScale
                    scaleY = resetScale
                }
                .then(
                    if (isManual) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateOverrides { current ->
                                    when (tab) {
                                        ProControlTab.ISO -> current.copy(iso = null)
                                        ProControlTab.SHUTTER -> current.copy(shutterTimeNanos = null)
                                        ProControlTab.FOCUS -> current.copy(manualFocusDiopters = null)
                                        ProControlTab.WB -> current.copy(whiteBalanceKelvin = null)
                                    }
                                }
                            }
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = stringResource(R.string.pro_value_auto),
                tint = NoctisColors.AccentAmber,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatShutter(nanos: Long): String {
    val seconds = nanos / 1_000_000_000.0
    return if (seconds >= 0.5) {
        String.format(Locale.US, "%.1fs", seconds)
    } else {
        val denom = (1.0 / seconds.coerceAtLeast(1e-5)).roundToInt().coerceAtLeast(1)
        "1/${denom}s"
    }
}
