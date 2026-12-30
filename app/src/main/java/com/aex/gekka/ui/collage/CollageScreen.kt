package com.aex.gekka.ui.collage

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.collage.components.CollageCanvas
import com.aex.gekka.ui.collage.components.CollageControlDock
import com.aex.gekka.ui.collage.components.CollageSlotPickerSheet
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.rememberGekkaHaptics
import kotlinx.coroutines.delay

/**
 * Full-screen Dark Editorial Collage Studio for 2-photo Diptych & 3-photo Triptych layouts.
 */
@Composable
fun CollageScreen(
    viewModel: CollageViewModel,
    onCollageExported: (MediaUri) -> Unit,
    onClose: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val haptics = rememberGekkaHaptics()
    var pendingSystemPickerSlot by remember { mutableIntStateOf(0) }
    var isDockExpanded by rememberSaveable { mutableStateOf(true) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.assignPhotoToSlot(pendingSystemPickerSlot, MediaUri(it.toString())) }
    }

    LaunchedEffect(state.exportedUri) {
        state.exportedUri?.let { uri ->
            haptics.shutterPress()
            onCollageExported(uri)
        }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to GekkaColors.BackgroundPure.copy(alpha = 0.80f),
                0.72f to GekkaColors.BackgroundPure.copy(alpha = 0.34f),
                1.0f to Color.Transparent
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
    ) {
        // 1. Fixed-bounds Collage Canvas (0px jump/rescale when toggling dock or switching tabs)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 56.dp, bottom = 52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    isDockExpanded = !isDockExpanded
                },
            contentAlignment = Alignment.Center
        ) {
            CollageCanvas(
                spec = state.spec,
                displayBitmaps = state.displayBitmaps,
                activePresetName = state.activePresetName,
                onSlotClick = { slotIdx ->
                    haptics.presetDetent()
                    viewModel.openSlotPicker(slotIdx)
                },
                onSlotDrag = viewModel::updateSlotOffset
            )

            if (state.isGradingPreview) {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // 2. Floating Top Bar over subtle top veil
        CollageTopBar(
            canSave = state.spec.isReadyToExport && !state.isExporting,
            isExporting = state.isExporting,
            onBack = onClose,
            onSave = {
                haptics.shutterPress()
                viewModel.exportCollage()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .background(topVeil)
        )

        // 3. Floating Bottom Dock over smooth AMOLED gradient veil
        CollageControlDock(
            spec = state.spec,
            presets = state.presets,
            selectedTab = state.selectedTab,
            isExpanded = isDockExpanded,
            onSelectTab = { tab ->
                haptics.dialTick()
                if (isDockExpanded && state.selectedTab == tab) {
                    isDockExpanded = false
                } else {
                    viewModel.selectTab(tab)
                    isDockExpanded = true
                }
            },
            onSelectLayout = { layout ->
                haptics.presetDetent()
                viewModel.selectLayout(layout)
            },
            onSelectAspectRatio = { ratio ->
                haptics.dialTick()
                viewModel.selectAspectRatio(ratio)
            },
            onSelectPaper = { paper ->
                haptics.dialTick()
                viewModel.selectPaper(paper)
            },
            onSelectSpacing = { spacing ->
                haptics.dialTick()
                viewModel.selectSpacing(spacing)
            },
            onToggleFooterStamp = {
                haptics.dialTick()
                viewModel.toggleFooterStamp()
            },
            onSelectUnifiedPreset = { presetId ->
                haptics.presetDetent()
                viewModel.selectUnifiedPreset(presetId)
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        state.feedback?.let { fb ->
            val message = when (fb) {
                CollageFeedback.INSUFFICIENT_STORAGE -> stringResource(R.string.feedback_low_storage)
                CollageFeedback.EXPORT_FAILED -> stringResource(R.string.collage_export_failed)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
            ) {
                FeedbackBanner(text = message)
            }
        }

        state.activePickerSlotIndex?.let { slotIdx ->
            val count = state.spec.layout.slotCount
            val hasPhoto = state.spec.activeSlotUris.getOrNull(slotIdx) != null
            CollageSlotPickerSheet(
                slotIndex = slotIdx,
                slotCount = count,
                hasPhotoInSlot = hasPhoto,
                recentPhotos = state.recentPhotos,
                thumbnails = state.recentThumbnails,
                onRequestThumbnail = viewModel::ensureThumbnailLoaded,
                onPickRecentPhoto = { uri ->
                    haptics.presetDetent()
                    viewModel.assignPhotoToSlot(slotIdx, uri)
                },
                onPickFromSystemGallery = {
                    pendingSystemPickerSlot = slotIdx
                    viewModel.dismissSlotPicker()
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onSwapWithNextSlot = {
                    haptics.presetDetent()
                    val target = (slotIdx + 1) % count
                    viewModel.swapSlots(slotIdx, target)
                },
                onRecenterSlot = {
                    haptics.dialTick()
                    viewModel.resetSlotOffset(slotIdx)
                },
                onDismiss = viewModel::dismissSlotPicker
            )
        }
    }
}

@Composable
private fun CollageTopBar(
    canSave: Boolean,
    isExporting: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = GekkaDimens.SpaceSm, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = GekkaColors.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = stringResource(R.string.collage_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = GekkaColors.TextPrimary
        )

        Box(
            modifier = Modifier
                .clickable(enabled = canSave, role = Role.Button, onClick = onSave)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (canSave) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.30f)
                )
            }
        }
    }
}
