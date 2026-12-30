package com.aex.gekka.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider

/**
 * Compact 3-Row Symmetrical Inline Filter Studio with Transient Situation Hint:
 * - Quiet top transient caption (zero layout shift): fades in when opening or switching preset,
 *   then auto-fades out after 2.6s so the viewfinder stays uncluttered and never occluded by thumb.
 * - Row 1: Preset category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern`) + `Atur`.
 * - Row 2: Color-swatch [PresetCarousel] directly beneath its parent tabs.
 * - Row 3: Material 3 Expressive split-track [GekkaExpressiveSlider] in the prime thumb zone.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    tagline: String,
    tweak: SimpleTweak,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenTweakSheet: () -> Unit,
    previewThumbnails: Map<String, Bitmap> = emptyMap()
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) { activeTab.filterPresets(presets) }
    val hasFineTweak = tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f

    val hintShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Persistent Title + Description hint while LookDrawer is open (crossfades cleanly on switch)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .padding(horizontal = GekkaDimens.SpaceMd),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = tagline,
                transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                label = "look_drawer_tagline"
            ) { hintText ->
                val (hintTitle, hintDesc) = GekkaStringMapper.splitTagline(hintText)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = hintTitle,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = hintShadow
                        ),
                        color = GekkaColors.TextPrimary.copy(alpha = 0.94f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hintDesc.isNotEmpty()) {
                        Text(
                            text = hintDesc,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 11.5.sp,
                                shadow = hintShadow
                            ),
                            color = GekkaColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Row 1: Symmetrically aligned `16dp` tabs + right-flush `Atur` button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PresetTabRow(
                tabs = visibleTabs,
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                contentPadding = PaddingValues(start = 8.dp, end = 4.dp),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onOpenTweakSheet,
                modifier = Modifier.size(GekkaDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.action_tweak),
                    tint = if (hasFineTweak) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Row 2: Live-Thumbnail + Swatch Preset Strip directly below parent category tabs
        PresetCarousel(
            presets = filteredPresets,
            activePresetId = activePresetId,
            onSelectPreset = onSelectPreset,
            previewThumbnails = previewThumbnails
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Row 3: M3 Expressive Split-Track Intensity Slider in prime thumb reach
        GekkaExpressiveSlider(
            value = tweak.intensity,
            onValueChange = onIntensityChange,
            modifier = Modifier.padding(horizontal = GekkaDimens.SpaceMd)
        )
    }
}
