package com.aex.gekka.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aex.gekka.R
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SmartHint
import com.aex.gekka.domain.model.SmartHintAction
import com.aex.gekka.domain.model.SmartHintType
import com.aex.gekka.ui.camera.components.PresetTabRow
import com.aex.gekka.ui.camera.components.RecordingTimerPill
import com.aex.gekka.ui.camera.components.SaveCustomPresetDialog
import com.aex.gekka.ui.camera.components.SmartHintChip
import com.aex.gekka.ui.theme.GekkaTheme
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeComponentsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun saveCustomPresetDialogRendersSuggestedNameAndTrimsOnConfirm() {
        var confirmedName: String? = null
        composeRule.setContent {
            GekkaTheme {
                SaveCustomPresetDialog(
                    suggestedName = "  Gold 200 · Warm  ",
                    onConfirm = { confirmedName = it },
                    onDismiss = {}
                )
            }
        }

        val saveLabel = context.getString(R.string.action_save)
        composeRule.onNodeWithText("  Gold 200 · Warm  ").assertIsDisplayed()
        composeRule.onNodeWithText(saveLabel).performClick()
        assertEquals("Gold 200 · Warm", confirmedName)
    }

    @Test
    fun presetTabRowSelectsClickedTab() {
        var selectedTab: PresetTab? = null
        val tabs = listOf(PresetTab.DAILY_PICKS, PresetTab.ANALOG, PresetTab.MODERN)
        composeRule.setContent {
            GekkaTheme {
                PresetTabRow(
                    tabs = tabs.toImmutableList(),
                    activeTab = PresetTab.DAILY_PICKS,
                    onSelectTab = { selectedTab = it }
                )
            }
        }

        val analogLabel = context.getString(R.string.category_analog)
        composeRule.onNodeWithText(analogLabel).assertIsDisplayed().performClick()
        assertEquals(PresetTab.ANALOG, selectedTab)
    }

    @Test
    fun recordingTimerPillFormatsTimeAndShowsPausedLabel() {
        composeRule.setContent {
            GekkaTheme {
                RecordingTimerPill(
                    elapsedSeconds = 65,
                    isPaused = true,
                    isMuted = false
                )
            }
        }

        val pausedLabel = context.getString(R.string.video_state_paused).uppercase()
        composeRule.onNodeWithText("01:05").assertIsDisplayed()
        composeRule.onNodeWithText(pausedLabel).assertIsDisplayed()
    }

    @Test
    fun smartHintChipRendersAndInvokesApplyOnClick() {
        var applied = false
        val hint = SmartHint(
            id = "hint_low_light",
            type = SmartHintType.LOW_LIGHT_NIGHT,
            action = SmartHintAction.Acknowledge
        )
        composeRule.setContent {
            GekkaTheme {
                SmartHintChip(
                    hint = hint,
                    onApply = { applied = true },
                    onDismiss = {}
                )
            }
        }

        val hintText = context.getString(R.string.hint_low_light_night)
        composeRule.onNodeWithText(hintText).assertIsDisplayed().performClick()
        assertTrue(applied)
    }
}
