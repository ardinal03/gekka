package com.aex.gekka.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Safe window-inset modifiers that union `systemBars` + `displayCutout` per edge without
 * double-counting the top punch-hole cutout or leaking top cutout padding into bottom docks/sheets.
 */
@Composable
fun Modifier.gekkaTopBarInsets(): Modifier = windowInsetsPadding(
    WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
)

@Composable
fun Modifier.gekkaBottomBarInsets(): Modifier = windowInsetsPadding(
    WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
)

@Composable
fun Modifier.gekkaSheetTopClearance(): Modifier = windowInsetsPadding(
    WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
)

@Composable
fun Modifier.gekkaFullScreenInsets(): Modifier = windowInsetsPadding(
    WindowInsets.systemBars.union(WindowInsets.displayCutout)
)
