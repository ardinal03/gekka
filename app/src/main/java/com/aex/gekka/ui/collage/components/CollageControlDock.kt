package com.aex.gekka.ui.collage.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CollageAspectRatio
import com.aex.gekka.domain.model.CollageLayoutType
import com.aex.gekka.domain.model.CollagePaperStyle
import com.aex.gekka.domain.model.CollageSpacing
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.ui.camera.components.presetSwatchColors
import com.aex.gekka.ui.collage.CollageToolTab
import com.aex.gekka.ui.settings.components.SettingsSlidingSegmentedBar
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Compact Dark Leica 3-tab bottom studio dock (`Layout · Kertas · Warna`) for Collage Studio.
 */
@Composable
internal fun CollageControlDock(
    spec: CollageSpec,
    presets: List<CameraPreset>,
    selectedTab: CollageToolTab,
    onSelectTab: (CollageToolTab) -> Unit,
    onSelectLayout: (CollageLayoutType) -> Unit,
    onSelectAspectRatio: (CollageAspectRatio) -> Unit,
    onSelectPaper: (CollagePaperStyle) -> Unit,
    onSelectSpacing: (CollageSpacing) -> Unit,
    onToggleFooterStamp: () -> Unit,
    onSelectUnifiedPreset: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GekkaColors.BackgroundPure)
            .navigationBarsPadding()
            .padding(top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (selectedTab) {
            CollageToolTab.LAYOUT -> LayoutControlsPane(
                spec = spec,
                onSelectLayout = onSelectLayout,
                onSelectAspectRatio = onSelectAspectRatio
            )
            CollageToolTab.PAPER -> PaperControlsPane(
                spec = spec,
                onSelectPaper = onSelectPaper,
                onSelectSpacing = onSelectSpacing,
                onToggleFooterStamp = onToggleFooterStamp
            )
            CollageToolTab.LOOK -> LookControlsPane(
                selectedPresetId = spec.unifiedPresetId,
                presets = presets,
                onSelectPreset = onSelectUnifiedPreset
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GekkaDimens.SpaceMd),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CollageTabButton(
                label = stringResource(R.string.collage_tab_layout),
                selected = selectedTab == CollageToolTab.LAYOUT,
                hasDot = false,
                onClick = { onSelectTab(CollageToolTab.LAYOUT) },
                modifier = Modifier.weight(1f)
            )
            CollageTabButton(
                label = stringResource(R.string.collage_tab_paper),
                selected = selectedTab == CollageToolTab.PAPER,
                hasDot = spec.showFooterStamp || spec.paper != CollagePaperStyle.WHITE,
                onClick = { onSelectTab(CollageToolTab.PAPER) },
                modifier = Modifier.weight(1f)
            )
            CollageTabButton(
                label = stringResource(R.string.collage_tab_look),
                selected = selectedTab == CollageToolTab.LOOK,
                hasDot = spec.unifiedPresetId != null,
                onClick = { onSelectTab(CollageToolTab.LOOK) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LayoutControlsPane(
    spec: CollageSpec,
    onSelectLayout: (CollageLayoutType) -> Unit,
    onSelectAspectRatio: (CollageAspectRatio) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val layouts = listOf(
            CollageLayoutType.DIPTYCH_SIDE to R.string.collage_layout_side,
            CollageLayoutType.DIPTYCH_STACK to R.string.collage_layout_stack,
            CollageLayoutType.TRIPTYCH_STRIP to R.string.collage_layout_strip,
            CollageLayoutType.EDITORIAL_HERO_THREE to R.string.collage_layout_hero
        )
        SettingsSlidingSegmentedBar(
            count = layouts.size,
            selectedIndex = layouts.indexOfFirst { it.first == spec.layout }.coerceAtLeast(0)
        ) {
            layouts.forEach { (type, labelRes) ->
                SegmentOptionText(
                    label = stringResource(labelRes),
                    selected = spec.layout == type,
                    onClick = { onSelectLayout(type) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val ratios = listOf(
            CollageAspectRatio.FEED_4_5 to R.string.collage_ratio_feed,
            CollageAspectRatio.SQUARE_1_1 to R.string.collage_ratio_square,
            CollageAspectRatio.STORY_9_16 to R.string.collage_ratio_story
        )
        SettingsSlidingSegmentedBar(
            count = ratios.size,
            selectedIndex = ratios.indexOfFirst { it.first == spec.aspectRatio }.coerceAtLeast(0)
        ) {
            ratios.forEach { (ratio, labelRes) ->
                SegmentOptionText(
                    label = stringResource(labelRes),
                    selected = spec.aspectRatio == ratio,
                    onClick = { onSelectAspectRatio(ratio) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PaperControlsPane(
    spec: CollageSpec,
    onSelectPaper: (CollagePaperStyle) -> Unit,
    onSelectSpacing: (CollageSpacing) -> Unit,
    onToggleFooterStamp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val papers = listOf(
            Triple(CollagePaperStyle.WHITE, R.string.collage_paper_white, Color(0xFFFAFAFA)),
            Triple(CollagePaperStyle.CREAM, R.string.collage_paper_cream, Color(0xFFF6F2E9)),
            Triple(CollagePaperStyle.MATTE_BLACK, R.string.collage_paper_black, Color(0xFF141416))
        )
        SettingsSlidingSegmentedBar(
            count = papers.size,
            selectedIndex = papers.indexOfFirst { it.first == spec.paper }.coerceAtLeast(0)
        ) {
            papers.forEach { (paper, labelRes, swatch) ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelectPaper(paper) }
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(swatch)
                            .border(
                                0.5.dp,
                                if (spec.paper == paper) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.35f),
                                RoundedCornerShape(2.dp)
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (spec.paper == paper) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (spec.paper == paper) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToggleActionPill(
                label = stringResource(
                    if (spec.spacing == CollageSpacing.TIGHT) R.string.collage_spacing_tight else R.string.collage_spacing_airy
                ),
                active = spec.spacing == CollageSpacing.AIRY,
                onClick = {
                    val next = if (spec.spacing == CollageSpacing.AIRY) CollageSpacing.TIGHT else CollageSpacing.AIRY
                    onSelectSpacing(next)
                },
                modifier = Modifier.weight(1f)
            )
            ToggleActionPill(
                label = stringResource(R.string.collage_footer_stamp),
                active = spec.showFooterStamp,
                onClick = onToggleFooterStamp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LookControlsPane(
    selectedPresetId: String?,
    presets: List<CameraPreset>,
    onSelectPreset: (String?) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.collage_unify_look_hint),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = GekkaColors.TextSecondary,
            modifier = Modifier.padding(horizontal = GekkaDimens.SpaceMd)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = GekkaDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "collage_look_original") {
                LookChip(
                    label = stringResource(R.string.preset_original_name),
                    accentColor = null,
                    selected = selectedPresetId == null,
                    onClick = { onSelectPreset(null) }
                )
            }
            items(presets, key = { it.id }) { preset ->
                val swatch = remember(preset.id) { presetSwatchColors(preset.id).getOrNull(1) }
                LookChip(
                    label = preset.name,
                    accentColor = swatch,
                    selected = selectedPresetId == preset.id,
                    onClick = { onSelectPreset(preset.id) }
                )
            }
        }
    }
}

@Composable
private fun LookChip(
    label: String,
    accentColor: Color?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) GekkaColors.AccentAmber.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (accentColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SegmentOptionText(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color by animateColorAsState(
        targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.78f),
        animationSpec = tween(160),
        label = "collage_seg_color"
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToggleActionPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.04f))
            .border(
                width = 0.75.dp,
                color = if (active) GekkaColors.AccentAmber.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) GekkaColors.AccentAmber else GekkaColors.TextSecondary.copy(alpha = 0.45f))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (active) GekkaColors.TextPrimary else GekkaColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CollageTabButton(
    label: String,
    selected: Boolean,
    hasDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.72f)
            )
            if (hasDot && !selected) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(GekkaColors.AccentAmber)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 18.dp else 0.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}
