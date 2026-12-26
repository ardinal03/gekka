package com.aex.noctis.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.settings.components.CustomPresetManagerSection
import com.aex.noctis.ui.settings.components.DeviceTierStatusCard
import com.aex.noctis.ui.settings.components.ImportLutActionRow
import com.aex.noctis.ui.settings.components.RenamePresetDialog
import com.aex.noctis.ui.settings.components.SettingsSwitchRow
import com.aex.noctis.ui.settings.components.SignatureFrameSettingsRow
import com.aex.noctis.ui.settings.components.VideoQualitySelectorRow
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importCubeLutFromUri(it.toString()) }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.onSheetDismissed() }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoctisColors.SurfaceElevated,
        shape = RoundedCornerShape(topStart = NoctisDimens.SheetCorner, topEnd = NoctisDimens.SheetCorner)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = NoctisDimens.SpaceXl, vertical = NoctisDimens.SpaceMd)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = NoctisColors.TextPrimary
            )

            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb ->
                    val text = when (fb) {
                        is SettingsFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, fb.name)
                        SettingsFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
                    }
                    FeedbackBanner(text = text)
                }
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            DeviceTierStatusCard(deviceIdentity = state.deviceIdentity)

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            ImportLutActionRow(onClick = { cubePickerLauncher.launch(arrayOf("*/*")) })

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            VideoQualitySelectorRow(
                selected = state.settings.videoQuality,
                onSelect = viewModel::setVideoQuality
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            HorizontalDivider(color = NoctisColors.DividerSubtle)
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            SignatureFrameSettingsRow(
                config = state.settings.signatureFrame,
                onToggleEnabled = viewModel::setSignatureFrameEnabled,
                onSelectStyle = viewModel::setSignatureFrameStyle
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_pro_mode_title),
                subtitle = stringResource(R.string.settings_pro_mode_subtitle),
                checked = state.settings.proModeEnabled,
                onCheckedChange = viewModel::setProModeEnabled
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            HorizontalDivider(color = NoctisColors.DividerSubtle)
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

            CustomPresetManagerSection(
                customPresets = state.customPresets,
                onRenameClick = viewModel::startRenamePreset,
                onDeleteClick = viewModel::deletePreset
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXl))
            Text(
                text = stringResource(R.string.brand_attribution),
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        }
    }

    state.renamingPreset?.let { preset ->
        RenamePresetDialog(
            initialName = preset.name,
            onConfirm = viewModel::confirmRenamePreset,
            onDismiss = viewModel::dismissRenameDialog
        )
    }
}
