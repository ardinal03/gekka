package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.camera.WhiteBalanceKelvinMapper
import com.aex.noctis.domain.model.ProOverrides
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ProControlTab {
    ISO, SHUTTER, FOCUS, WB
}

/**
 * Seamless Zero-Pill Manual Pro Bar (strictly hidden unless `Mode Pro (Lanjutan)` is enabled).
 * - Hoists [activeTab] so tapping the viewfinder outside the Pro bar cleanly closes the open Pro
 *   slider instead of triggering tap-to-focus.
 * - Includes a dedicated 1-tap `×` exit button on the trailing edge to exit Mode Pro directly.
 */
@Composable
fun HiddenProBar(
    overrides: ProOverrides,
    activeTab: ProControlTab?,
    isoRange: IntRange,
    shutterRangeNanos: LongRange,
    maxFocusDiopters: Float,
    onSelectTab: (ProControlTab?) -> Unit,
    onUpdateOverrides: ((ProOverrides) -> ProOverrides) -> Unit,
    onExitProMode: () -> Unit
) {
    val autoLabel = stringResource(R.string.pro_value_auto)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        activeTab?.let { tab ->
            ProControlSliderStrip(
                tab = tab,
                overrides = overrides,
                isoRange = isoRange,
                shutterRangeNanos = shutterRangeNanos,
                maxFocusDiopters = maxFocusDiopters,
                onUpdateOverrides = onUpdateOverrides
            )
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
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
            // Direct 1-tap exit point out of Mode Pro
            Box(
                modifier = Modifier
                    .size(NoctisDimens.MinTouchTarget)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                        ),
                        role = Role.Button,
                        onClick = onExitProMode
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_exit_pro),
                    tint = NoctisColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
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
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.26f)
                ),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NoctisColors.TextSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected || isManual) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (isManual || selected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(2.dp)
                .background(if (selected) NoctisColors.AccentAmber else Color.Transparent)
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
    val autoLabel = stringResource(R.string.pro_value_auto)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                    ),
                    role = Role.Button
                ) {
                    onUpdateOverrides { current ->
                        when (tab) {
                            ProControlTab.ISO -> current.copy(iso = null)
                            ProControlTab.SHUTTER -> current.copy(shutterTimeNanos = null)
                            ProControlTab.FOCUS -> current.copy(manualFocusDiopters = null)
                            ProControlTab.WB -> current.copy(whiteBalanceKelvin = null)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = autoLabel,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        when (tab) {
            ProControlTab.ISO -> {
                val minIso = isoRange.first.coerceAtLeast(50).toFloat()
                val maxIso = isoRange.last.coerceAtLeast(isoRange.first + 100).toFloat()
                val cur = (overrides.iso ?: 200).toFloat().coerceIn(minIso, maxIso)
                NoctisSlider(
                    value = cur,
                    onValueChange = { v ->
                        val snapped = ((v / 50f).roundToInt() * 50).coerceIn(isoRange.first, isoRange.last)
                        onUpdateOverrides { it.copy(iso = snapped) }
                    },
                    valueRange = minIso..maxIso,
                    modifier = Modifier.weight(1f)
                )
            }

            ProControlTab.SHUTTER -> {
                val minLog = ln(shutterRangeNanos.first.coerceAtLeast(100_000L).toDouble()).toFloat()
                val maxLog = ln(shutterRangeNanos.last.coerceAtLeast(shutterRangeNanos.first + 1L).toDouble()).toFloat()
                val curLog = ln((overrides.shutterTimeNanos ?: 8_000_000L).toDouble()).toFloat().coerceIn(minLog, maxLog)
                NoctisSlider(
                    value = curLog,
                    onValueChange = { v ->
                        val nanos = exp(v.toDouble()).toLong()
                            .coerceIn(shutterRangeNanos.first, shutterRangeNanos.last)
                        onUpdateOverrides { it.copy(shutterTimeNanos = nanos) }
                    },
                    valueRange = minLog..maxLog,
                    modifier = Modifier.weight(1f)
                )
            }

            ProControlTab.FOCUS -> {
                val cur = (overrides.manualFocusDiopters ?: 0f).coerceIn(0f, maxFocusDiopters)
                NoctisSlider(
                    value = cur,
                    onValueChange = { v -> onUpdateOverrides { it.copy(manualFocusDiopters = v) } },
                    valueRange = 0f..maxFocusDiopters,
                    modifier = Modifier.weight(1f)
                )
            }

            ProControlTab.WB -> {
                val minK = WhiteBalanceKelvinMapper.MIN_KELVIN.toFloat()
                val maxK = WhiteBalanceKelvinMapper.MAX_KELVIN.toFloat()
                val cur = (overrides.whiteBalanceKelvin ?: 5200).toFloat().coerceIn(minK, maxK)
                NoctisSlider(
                    value = cur,
                    onValueChange = { v ->
                        val snapped = ((v / 100f).roundToInt() * 100)
                            .coerceIn(WhiteBalanceKelvinMapper.MIN_KELVIN, WhiteBalanceKelvinMapper.MAX_KELVIN)
                        onUpdateOverrides { it.copy(whiteBalanceKelvin = snapped) }
                    },
                    valueRange = minK..maxK,
                    modifier = Modifier.weight(1f)
                )
            }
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
