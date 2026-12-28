package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisDialogTextField
import com.aex.noctis.ui.theme.NoctisEditorialDialog
import kotlin.math.abs

private const val MAX_PRESET_NAME_LENGTH = 40

/**
 * Generates a natural Indonesian preset name suggestion from the dominant tweak axis so newbies
 * can save a custom preset in 1 tap without struggling to invent a name (e.g. `"Gold 200 · Hangat"`).
 */
fun suggestCustomPresetName(basePresetName: String, tweak: SimpleTweak): String {
    val axes = listOf(
        abs(tweak.warmth) to if (tweak.warmth >= 0f) "Warm" else "Cool",
        abs(tweak.brightness) to if (tweak.brightness >= 0f) "Bright" else "Dark",
        abs(tweak.clarity) to if (tweak.clarity >= 0f) "Crisp" else "Soft"
    )
    val dominant = axes.maxByOrNull { it.first }
    val mood = if (dominant != null && dominant.first >= 0.05f) dominant.second else "Subtle"
    return "$basePresetName · $mood".take(MAX_PRESET_NAME_LENGTH)
}

@Composable
fun suggestLocalizedPresetName(basePresetName: String, tweak: SimpleTweak): String {
    val axes = listOf(
        abs(tweak.warmth) to if (tweak.warmth >= 0f) R.string.mood_warm else R.string.mood_cool,
        abs(tweak.brightness) to if (tweak.brightness >= 0f) R.string.mood_bright else R.string.mood_dark,
        abs(tweak.clarity) to if (tweak.clarity >= 0f) R.string.mood_crisp else R.string.mood_soft
    )
    val dominant = axes.maxByOrNull { it.first }
    val moodRes = if (dominant != null && dominant.first >= 0.05f) dominant.second else R.string.mood_subtle
    val mood = stringResource(moodRes)
    return "$basePresetName · $mood".take(MAX_PRESET_NAME_LENGTH)
}

@Composable
fun SaveCustomPresetDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    suggestedName: String = ""
) {
    val textState = rememberTextFieldState(initialText = suggestedName.take(MAX_PRESET_NAME_LENGTH))
    val trimmed = textState.text.toString().trim()

    NoctisEditorialDialog(
        title = stringResource(R.string.dialog_save_preset_title),
        confirmLabel = stringResource(R.string.action_save),
        confirmEnabled = trimmed.isNotEmpty(),
        onConfirm = { onConfirm(trimmed) },
        onDismiss = onDismiss
    ) {
        NoctisDialogTextField(
            state = textState,
            placeholder = stringResource(R.string.dialog_save_preset_hint),
            maxLength = MAX_PRESET_NAME_LENGTH,
            onDone = { if (trimmed.isNotEmpty()) onConfirm(trimmed) }
        )
    }
}
