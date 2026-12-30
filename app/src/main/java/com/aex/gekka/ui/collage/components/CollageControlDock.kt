package com.aex.gekka.ui.collage.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.aex.gekka.ui.collage.CollageToolTab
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
    isExpanded: Boolean,
    onSelectTab: (CollageToolTab) -> Unit,
    onSelectLayout: (CollageLayoutType) -> Unit,
    onSelectAspectRatio: (CollageAspectRatio) -> Unit,
    onSelectPaper: (CollagePaperStyle) -> Unit,
    onSelectSpacing: (CollageSpacing) -> Unit,
    onToggleFooterStamp: () -> Unit,
    onSelectUnifiedPreset: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val bottomVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.18f to GekkaColors.BackgroundPure.copy(alpha = 0.78f),
                1.0f to GekkaColors.BackgroundPure.copy(alpha = 0.96f)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bottomVeil)
            .navigationBarsPadding()
            .padding(top = if (isExpanded) 12.dp else 4.dp, bottom = 8.dp)
    ) {
        // Fixed-height pane container guarantees 0px jump across all 3 tabs;
        // tapping the active tab collapses smoothly over the immutable full-screen canvas.
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                        label = "collage_dock_pane"
                    ) { tab ->
                        when (tab) {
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
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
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
                selected = isExpanded && selectedTab == CollageToolTab.LAYOUT,
                hasDot = false,
                onClick = { onSelectTab(CollageToolTab.LAYOUT) },
                modifier = Modifier.weight(1f)
            )
            CollageTabButton(
                label = stringResource(R.string.collage_tab_paper),
                selected = isExpanded && selectedTab == CollageToolTab.PAPER,
                hasDot = spec.showFooterStamp || spec.paper != CollagePaperStyle.WHITE,
                onClick = { onSelectTab(CollageToolTab.PAPER) },
                modifier = Modifier.weight(1f)
            )
            CollageTabButton(
                label = stringResource(R.string.collage_tab_look),
                selected = isExpanded && selectedTab == CollageToolTab.LOOK,
                hasDot = spec.unifiedPresetId != null,
                onClick = { onSelectTab(CollageToolTab.LOOK) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun SegmentOptionText(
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
