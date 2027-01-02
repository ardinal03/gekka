package com.aex.gekka.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import kotlinx.collections.immutable.ImmutableList
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Editorial underlined preset taxonomy tabs (`★ Pilihan`, `Analog`, `2000s CCD`, `Modern`,
 * plus conditional `Kustom`) shared by Camera [LookDrawer] and Gallery Re-Preset Editor.
 */
@Composable
fun PresetTabRow(
    tabs: ImmutableList<PresetTab>,
    activeTab: PresetTab,
    onSelectTab: (PresetTab) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = GekkaDimens.SpaceMd)
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(tabs, key = { it.name }) { tab ->
            val selected = tab == activeTab
            val underlineFraction by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 500f),
                label = "preset_tab_underline"
            )
            val labelColor by animateColorAsState(
                targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextSecondary,
                animationSpec = tween(160),
                label = "preset_tab_color"
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(
                        selected = selected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = GekkaColors.AccentAmber.copy(alpha = 0.22f)
                        ),
                        role = Role.Tab,
                        onClick = { onSelectTab(tab) }
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(GekkaStringMapper.presetTabRes(tab)),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 7.dp)
                        .width(26.dp * underlineFraction)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(GekkaColors.AccentAmber)
                )
            }
        }
    }
}
