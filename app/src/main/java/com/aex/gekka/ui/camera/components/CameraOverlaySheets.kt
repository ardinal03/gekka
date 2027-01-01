package com.aex.gekka.ui.camera.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.camera.CaptureUiSlice
import com.aex.gekka.ui.camera.OverlayUiSlice
import com.aex.gekka.ui.camera.PresetUiSlice
import com.aex.gekka.ui.settings.SettingsSheet
import com.aex.gekka.ui.settings.SettingsViewModel

@Composable
internal fun CameraOverlaySheets(
    preset: PresetUiSlice,
    capture: CaptureUiSlice,
    overlay: OverlayUiSlice,
    settingsViewModel: SettingsViewModel,
    onCloseSettingsSheet: () -> Unit,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onResetFineTweak: () -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onCloseTweakSheet: () -> Unit,
    onConfirmSaveCustomPreset: (String) -> Unit,
    onCloseSavePresetDialog: () -> Unit
) {
    SettingsSheet(
        visible = overlay.isSettingsSheetOpen,
        viewModel = settingsViewModel,
        onDismiss = onCloseSettingsSheet
    )

    SimpleTweakSheet(
        visible = overlay.isTweakSheetOpen,
        presetName = preset.activePreset.name,
        tweak = preset.tweak,
        hasExtraPresetOverrides = preset.opticalFx.grain != preset.activePreset.defaultOpticalFx.grain ||
            preset.opticalFx.glowEnabled != preset.activePreset.defaultOpticalFx.glowEnabled,
        onUpdateTweak = onUpdateTweak,
        onReset = onResetFineTweak,
        onSaveNewPresetClick = onOpenSavePresetDialog,
        onDismiss = onCloseTweakSheet
    )

    SelfieScreenFlashOverlay(
        visible = capture.isSelfieScreenFlashActive,
        modifier = Modifier.fillMaxSize()
    )

    if (overlay.isSavePresetDialogOpen) {
        SaveCustomPresetDialog(
            suggestedName = suggestLocalizedPresetName(preset.activePreset.name, preset.tweak),
            onConfirm = onConfirmSaveCustomPreset,
            onDismiss = onCloseSavePresetDialog
        )
    }
}
