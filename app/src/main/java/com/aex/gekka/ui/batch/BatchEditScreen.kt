package com.aex.gekka.ui.batch

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.batch.components.BatchAddPhotosSheet
import com.aex.gekka.ui.batch.components.BatchExportDoneOverlay
import com.aex.gekka.ui.batch.components.BatchExportProgressOverlay
import com.aex.gekka.ui.batch.components.BatchPhotoStrip
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.camera.components.PresetCarousel
import com.aex.gekka.ui.camera.components.PresetTabRow
import com.aex.gekka.ui.editor.components.EditorEffectsPane
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider
import com.aex.gekka.ui.theme.rememberGekkaHaptics
import kotlinx.coroutines.delay

/**
 * Full-screen Batch Preset Studio (`v3.6-C`):
 * Apply 1 preset + intensity + Optical FX + 4-style Signature Frame to up to 20 photos at once,
 * tapping any thumbnail to inspect live WYSIWYG output before serial export.
 */
@Composable
fun BatchEditScreen(
    viewModel: BatchEditViewModel,
    onShareAllSaved: (List<MediaUri>) -> Unit,
    onOpenGallerySaved: (MediaUri) -> Unit,
    onClose: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val haptics = rememberGekkaHaptics()

    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(GekkaConstants.Storage.MAX_BATCH_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPhotos(uris.map { MediaUri(it.toString()) })
        }
    }

    LaunchedEffect(state.feedback) {
        if (state.feedback != null) {
            delay(2_600L)
            viewModel.clearFeedback()
        }
    }

    BackHandler(enabled = state.isAddPickerOpen || state.isExporting) {
        when {
            state.isAddPickerOpen -> viewModel.setAddPickerOpen(false)
            state.isExporting -> viewModel.cancelExport()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: ← | Edit Banyak (N foto) | Simpan Semua
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, enabled = !state.isExporting) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = GekkaColors.TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.batch_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = GekkaColors.TextPrimary
                    )
                    if (state.photoUris.isNotEmpty()) {
                        Text(
                            text = "${
                                pluralStringResource(
                                    R.plurals.batch_photo_count,
                                    state.photoUris.size,
                                    state.photoUris.size
                                )
                            } · ${
                                stringResource(
                                    R.string.batch_count_badge,
                                    state.photoUris.size,
                                    GekkaConstants.Storage.MAX_BATCH_PHOTOS
                                )
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = GekkaColors.TextSecondary
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.batch_save_all),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (state.canExport) GekkaColors.AccentAmber else GekkaColors.TextSecondary.copy(alpha = 0.4f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = state.canExport, role = Role.Button) {
                            haptics.shutterPress()
                            viewModel.startBatchExport()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            // Center WYSIWYG Preview Canvas or Empty Prompt
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = GekkaDimens.SpaceMd, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val preview = state.activePreviewBitmap
                if (state.photoUris.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            tint = GekkaColors.AccentAmber,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.batch_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = GekkaColors.TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.batch_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = GekkaColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(GekkaColors.AccentAmber)
                                .clickable(role = Role.Button) { viewModel.setAddPickerOpen(true) }
                                .padding(horizontal = 20.dp, vertical = 11.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.batch_empty_cta),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black
                            )
                        }
                    }
                } else if (preview != null && !preview.isRecycled) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (state.isRenderingPreview && state.photoUris.isNotEmpty()) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(18.dp),
                        color = GekkaColors.AccentAmber,
                        strokeWidth = 2.dp
                    )
                }
            }

            // Horizontal Selected Photos Strip
            if (state.photoUris.isNotEmpty()) {
                BatchPhotoStrip(
                    photoUris = state.photoUris,
                    selectedIndex = state.selectedIndex,
                    thumbnails = state.thumbnails,
                    onSelectPhoto = { idx ->
                        haptics.dialTick()
                        viewModel.selectPhoto(idx)
                    },
                    onRemovePhoto = viewModel::removePhotoAt,
                    onOpenAddPicker = { viewModel.setAddPickerOpen(true) }
                )
            }

            // Compact 2-Tab Control Dock (Preset | Efek)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0A0C))
                    .padding(top = 6.dp, bottom = 6.dp)
            ) {
                when (state.activeToolTab) {
                    BatchToolTab.PRESET -> {
                        PresetTabRow(
                            tabs = state.availableTabs,
                            activeTab = state.selectedTab,
                            onSelectTab = viewModel::selectPresetTab
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PresetCarousel(
                            presets = state.visiblePresets,
                            activePresetId = state.activePreset.id,
                            onSelectPreset = { preset ->
                                haptics.presetDetent()
                                viewModel.selectPreset(preset)
                            },
                            previewThumbnails = state.presetThumbnails
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val isOriginal = state.activePreset.isOriginal
                        val activeSituation = stringResource(GekkaStringMapper.presetSituationRes(state.activePreset))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = GekkaDimens.SpaceMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedContent(
                                targetState = activeSituation,
                                transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                                label = "batch_preset_situation"
                            ) { hint ->
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = if (isOriginal) {
                                        GekkaColors.TextSecondary.copy(alpha = 0.48f)
                                    } else {
                                        GekkaColors.TextSecondary.copy(alpha = 0.80f)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 104.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            GekkaExpressiveSlider(
                                value = if (isOriginal) 0f else state.intensity,
                                onValueChange = viewModel::updateIntensity,
                                valueRange = 0f..1f,
                                enabled = !isOriginal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    BatchToolTab.EFFECTS -> {
                        EditorEffectsPane(
                            opticalFx = state.opticalFx,
                            signatureFrame = state.signatureFrame,
                            onCycleGrain = viewModel::cycleGrain,
                            onToggleGlow = viewModel::toggleGlow,
                            onToggleDateStamp = viewModel::toggleDateStamp,
                            onSelectSignatureFrame = viewModel::updateSignatureFrame
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .padding(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BatchTabButton(
                        label = stringResource(R.string.editor_tab_preset),
                        selected = state.activeToolTab == BatchToolTab.PRESET,
                        hasIndicator = false,
                        onClick = { viewModel.selectToolTab(BatchToolTab.PRESET) }
                    )
                    BatchTabButton(
                        label = stringResource(R.string.editor_tab_effects),
                        selected = state.activeToolTab == BatchToolTab.EFFECTS,
                        hasIndicator = state.hasEffectsOverride && state.activeToolTab != BatchToolTab.EFFECTS,
                        onClick = { viewModel.selectToolTab(BatchToolTab.EFFECTS) }
                    )
                }
            }
        }

        // Transient feedback banner
        val feedbackText = when (state.feedback) {
            BatchFeedback.LOW_STORAGE -> stringResource(R.string.feedback_low_storage)
            BatchFeedback.MAX_LIMIT_REACHED -> stringResource(R.string.batch_feedback_max_limit)
            BatchFeedback.TRUNCATED_SHARE -> pluralStringResource(
                R.plurals.batch_feedback_truncated,
                state.truncatedShareCount,
                state.truncatedShareCount
            )
            BatchFeedback.EXPORT_FAILED -> stringResource(R.string.batch_feedback_export_failed)
            null -> null
        }
        if (feedbackText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
            ) {
                FeedbackBanner(text = feedbackText)
            }
        }

        BatchAddPhotosSheet(
            visible = state.isAddPickerOpen,
            existingUris = state.photoUris.toSet(),
            remainingSlots = (GekkaConstants.Storage.MAX_BATCH_PHOTOS - state.photoUris.size).coerceAtLeast(0),
            recentPhotos = state.recentGalleryPhotos,
            recentThumbnails = state.recentThumbnails,
            onDismiss = { viewModel.setAddPickerOpen(false) },
            onPickFromDeviceGallery = {
                viewModel.setAddPickerOpen(false)
                multiPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onAddSelectedPhotos = viewModel::addPhotos
        )

        if (state.isExporting) {
            BatchExportProgressOverlay(
                progress = state.exportProgress,
                totalFallback = state.photoUris.size,
                onCancel = viewModel::cancelExport
            )
        }

        state.exportResult?.let { result ->
            BatchExportDoneOverlay(
                result = result,
                onShareAll = { onShareAllSaved(result.savedUris) },
                onOpenGallery = {
                    result.savedUris.firstOrNull()?.let(onOpenGallerySaved) ?: onClose()
                },
                onDone = {
                    viewModel.dismissExportResult()
                    onClose()
                }
            )
        }
    }
}

@Composable
private fun BatchTabButton(
    label: String,
    selected: Boolean,
    hasIndicator: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) GekkaColors.TextPrimary else GekkaColors.TextSecondary
            )
            if (hasIndicator) {
                Spacer(modifier = Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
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
