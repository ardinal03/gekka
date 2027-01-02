package com.aex.gekka.ui.editor

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.BuiltInPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorHistoryManagerTest {

    private fun snapshot(
        preset: CameraPreset = CameraPreset.ORIGINAL,
        brightness: Float = 0f,
        hasAppliedEdit: Boolean = !preset.isOriginal
    ): EditSnapshot = EditSnapshot(
        preset = preset,
        activeTab = PresetTab.DAILY_PICKS,
        tweak = SimpleTweak(brightness = brightness),
        opticalFx = OpticalFxState.OFF,
        signatureFrame = SignatureFrameConfig(enabled = false),
        cropTransform = PhotoCropTransform.IDENTITY,
        hasAppliedEdit = hasAppliedEdit,
        hasCustomizedOpticalFx = false
    )

    @Test
    fun `push undo redo round-trips snapshots and clears redo on new push`() {
        val history = EditorHistoryManager(maxHistorySize = 5)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        val s0 = snapshot(CameraPreset.ORIGINAL, brightness = 0f, hasAppliedEdit = false)
        val s1 = snapshot(BuiltInPresets.DEFAULT, brightness = 0.2f)
        val s2 = snapshot(BuiltInPresets.DEFAULT, brightness = 0.5f)

        history.push(s0)
        history.push(s1)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        val undone = history.undo(s2)
        assertEquals(s1, undone)
        assertTrue(history.canUndo)
        assertTrue(history.canRedo)

        val redone = history.redo(s1)
        assertEquals(s2, redone)
        assertFalse(history.canRedo)

        // Undoing and pushing a new branch clears redo stack
        history.undo(s2)
        assertTrue(history.canRedo)
        history.push(s1)
        assertFalse(history.canRedo)
        assertNull(history.redo(s2))
    }

    @Test
    fun `history is bounded to maxHistorySize`() {
        val history = EditorHistoryManager(maxHistorySize = 2)
        history.push(snapshot(brightness = 0.1f, hasAppliedEdit = true))
        history.push(snapshot(brightness = 0.2f, hasAppliedEdit = true))
        history.push(snapshot(brightness = 0.3f, hasAppliedEdit = true))

        val first = history.undo(snapshot(brightness = 0.4f, hasAppliedEdit = true))
        val second = history.undo(first!!)
        assertEquals(0.3f, first.tweak.brightness, 0.0001f)
        assertEquals(0.2f, second!!.tweak.brightness, 0.0001f)
        assertFalse(history.canUndo)
        assertNull(history.undo(second))
    }

    @Test
    fun `coalesced tweak pushes only once inside tweak window`() {
        val history = EditorHistoryManager()
        history.pushCoalescedTweak(snapshot(brightness = 0.1f, hasAppliedEdit = true), nowMs = 1_000L, windowMs = 600L)
        history.pushCoalescedTweak(snapshot(brightness = 0.2f, hasAppliedEdit = true), nowMs = 1_200L, windowMs = 600L)
        history.pushCoalescedTweak(snapshot(brightness = 0.3f, hasAppliedEdit = true), nowMs = 2_000L, windowMs = 600L)

        val pop1 = history.undo(snapshot(brightness = 0.4f, hasAppliedEdit = true))
        val pop2 = history.undo(pop1!!)
        assertEquals(0.3f, pop1.tweak.brightness, 0.0001f)
        assertEquals(0.1f, pop2!!.tweak.brightness, 0.0001f)
        assertFalse(history.canUndo)
    }

    @Test
    fun `different coalesce channels do not merge inside tweak window`() {
        val history = EditorHistoryManager()
        history.pushCoalescedTweak(
            snapshot(brightness = 0.2f, hasAppliedEdit = true),
            nowMs = 1_000L,
            windowMs = 600L,
            channel = CoalesceChannel.TWEAK
        )
        history.pushCoalescedTweak(
            snapshot(brightness = 0.3f, hasAppliedEdit = true),
            nowMs = 1_200L,
            windowMs = 600L,
            channel = CoalesceChannel.STRAIGHTEN
        )

        val pop1 = history.undo(snapshot(brightness = 0.4f, hasAppliedEdit = true))
        val pop2 = history.undo(pop1!!)
        assertEquals(0.3f, pop1.tweak.brightness, 0.0001f)
        assertEquals(0.2f, pop2!!.tweak.brightness, 0.0001f)
        assertFalse(history.canUndo)
    }
}
