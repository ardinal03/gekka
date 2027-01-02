package com.aex.gekka.ui.camera.components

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
import androidx.compose.foundation.selection.selectable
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
import com.aex.gekka.ui.theme.GekkaIcons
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.camera.WhiteBalanceKelvinMapper
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ProControlTab {
    ISO, SHUTTER, FOCUS, WB
}

private val STANDARD_ISO_STOPS = listOf(
    50, 64, 80, 100, 125, 160, 200, 250, 320, 400,
    500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 6400
)

private val STANDARD_SHUTTER_STOPS_NANOS = listOf(
    250_000L,       // 1/4000s
    500_000L,       // 1/2000s
    1_000_000L,     // 1/1000s
    2_000_000L,     // 1/500s
    4_000_000L,     // 1/250s
    6_250_000L,     // 1/160s
    8_000_000L,     // 1/125s
    12_500_000L,    // 1/80s
    16_666_667L,    // 1/60s
    25_000_000L,    // 1/40s
    33_333_333L,    // 1/30s
    66_666_667L,    // 1/15s
    125_000_000L,   // 1/8s
    250_000_000L,   // 1/4s
    500_000_000L,   // 1/2s
    1_000_000_000L, // 1.0s
    2_000_000_000L, // 2.0s
    4_000_000_000L  // 4.0s
)

/**
 * Dark Leica Hardware Manual Pro Bar (strictly hidden unless `Mode Pro` is enabled):
 * - Symmetrical 4-column `ISO · SS · MF · WB` strip (no trailing `×`, toggled via `⊞` or Settings).
 * - Equal-width photographic stop tables for ISO (1/3-stop) & Shutter Speed (Leica mechanical
 *   dial stops) + quadratic precision curve for Manual Focus, driving a smooth 120Hz
 *   `GekkaExpressiveSlider` with tactile click detents per stop.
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
            GekkaColors.TextPrimary
        } else {
            GekkaColors.TextPrimary.copy(alpha = 0.78f)
        },
        animationSpec = tween(160),
        label = "pro_tab_label"
    )
    val valueColor by animateColorAsState(
        targetValue = if (selected || isManual) {
            GekkaColors.AccentAmber
        } else {
            GekkaColors.TextPrimary.copy(alpha = 0.64f)
        },
        animationSpec = tween(160),
        label = "pro_tab_value"
    )
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.75f),
            offset = Offset(0f, 1f),
            blurRadius = 4f
        )
    }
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
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .selectable(
                selected = selected,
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
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                shadow = textShadow
            ),
            color = labelColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = GekkaHudFontFamily,
                fontSize = 11.5.sp,
                fontWeight = if (selected || isManual) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
                shadow = textShadow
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
                .background(GekkaColors.AccentAmber)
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
    val isoStops = remember(isoRange) {
        STANDARD_ISO_STOPS.filter { it in isoRange }.ifEmpty { listOf(isoRange.first, isoRange.last).distinct() }
    }
    val shutterStops = remember(shutterRangeNanos) {
        STANDARD_SHUTTER_STOPS_NANOS.filter { it in shutterRangeNanos }
            .ifEmpty { listOf(shutterRangeNanos.first, shutterRangeNanos.last).distinct() }
    }
    val safeMaxFocus = maxFocusDiopters.coerceAtLeast(1f)

    val isManual = when (tab) {
        ProControlTab.ISO -> overrides.iso != null
        ProControlTab.SHUTTER -> overrides.shutterTimeNanos != null
        ProControlTab.FOCUS -> overrides.manualFocusDiopters != null
        ProControlTab.WB -> overrides.whiteBalanceKelvin != null
    }

    val sliderRange: ClosedFloatingPointRange<Float>
    val committedPos: Float
    when (tab) {
        ProControlTab.ISO -> {
            val maxIdx = (isoStops.lastIndex).coerceAtLeast(1).toFloat()
            sliderRange = 0f..maxIdx
            val targetIso = overrides.iso ?: 200
            committedPos = nearestIndex(isoStops, targetIso).toFloat()
        }
        ProControlTab.SHUTTER -> {
            val maxIdx = (shutterStops.lastIndex).coerceAtLeast(1).toFloat()
            sliderRange = 0f..maxIdx
            val targetNs = overrides.shutterTimeNanos ?: 16_666_667L
            committedPos = nearestLongIndex(shutterStops, targetNs).toFloat()
        }
        ProControlTab.FOCUS -> {
            // Quadratic mapping gives 3x finer thumb precision on normal 0.5m..infinity focus
            sliderRange = 0f..1f
            val curDiopters = (overrides.manualFocusDiopters ?: 0f).coerceIn(0f, safeMaxFocus)
            committedPos = sqrt((curDiopters / safeMaxFocus).coerceIn(0f, 1f))
        }
        ProControlTab.WB -> {
            val minK = WhiteBalanceKelvinMapper.MIN_KELVIN.toFloat()
            val maxK = WhiteBalanceKelvinMapper.MAX_KELVIN.toFloat()
            sliderRange = minK..maxK
            committedPos = (overrides.whiteBalanceKelvin ?: 5200).toFloat().coerceIn(minK, maxK)
        }
    }

    var visualPos by remember(tab) { mutableFloatStateOf(committedPos) }
    val syncTolerance = when (tab) {
        ProControlTab.ISO, ProControlTab.SHUTTER -> 0.55f
        ProControlTab.WB -> 60f
        ProControlTab.FOCUS -> 0.03f
    }
    LaunchedEffect(tab, committedPos, isManual) {
        if (!isManual || abs(visualPos - committedPos) > syncTolerance) {
            visualPos = committedPos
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
        GekkaExpressiveSlider(
            value = visualPos,
            onValueChange = { next ->
                visualPos = next
                when (tab) {
                    ProControlTab.ISO -> {
                        val idx = next.roundToInt().coerceIn(0, isoStops.lastIndex)
                        val stopIso = isoStops[idx]
                        if (stopIso != overrides.iso) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateOverrides { it.copy(iso = stopIso) }
                        }
                    }
                    ProControlTab.SHUTTER -> {
                        val idx = next.roundToInt().coerceIn(0, shutterStops.lastIndex)
                        val stopNs = shutterStops[idx]
                        if (stopNs != overrides.shutterTimeNanos) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateOverrides { it.copy(shutterTimeNanos = stopNs) }
                        }
                    }
                    ProControlTab.FOCUS -> {
                        val t = next.coerceIn(0f, 1f)
                        val diopters = (t * t) * safeMaxFocus
                        onUpdateOverrides { it.copy(manualFocusDiopters = diopters) }
                    }
                    ProControlTab.WB -> {
                        val snapped = ((next / 100f).roundToInt() * 100)
                            .coerceIn(WhiteBalanceKelvinMapper.MIN_KELVIN, WhiteBalanceKelvinMapper.MAX_KELVIN)
                        if (snapped != overrides.whiteBalanceKelvin) {
                            onUpdateOverrides { it.copy(whiteBalanceKelvin = snapped) }
                        }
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
                .size(GekkaDimens.MinTouchTarget)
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
                imageVector = GekkaIcons.Refresh,
                contentDescription = stringResource(R.string.pro_value_auto),
                tint = GekkaColors.AccentAmber,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun nearestIndex(stops: List<Int>, target: Int): Int =
    stops.indices.minByOrNull { abs(stops[it] - target) } ?: 0

private fun nearestLongIndex(stops: List<Long>, target: Long): Int =
    stops.indices.minByOrNull { abs(stops[it] - target) } ?: 0

private fun formatShutter(nanos: Long): String {
    val seconds = nanos / 1_000_000_000.0
    return if (seconds >= 0.95) {
        String.format(Locale.US, "%.0fs", seconds)
    } else if (seconds >= 0.45) {
        "1/2s"
    } else {
        val denom = (1.0 / seconds.coerceAtLeast(1e-5)).roundToInt().coerceAtLeast(1)
        "1/${denom}s"
    }
}
