package com.aex.gekka.ui.editor

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak

internal data class EditSnapshot(
    val preset: CameraPreset,
    val activeTab: PresetTab,
    val tweak: SimpleTweak,
    val opticalFx: OpticalFxState,
    val signatureFrame: SignatureFrameConfig,
    val cropTransform: PhotoCropTransform,
    val hasAppliedEdit: Boolean,
    val hasCustomizedOpticalFx: Boolean
)

/**
 * Bounded undo/redo history stack for the Gallery Re-Preset Studio.
 */
internal class EditorHistoryManager(
    private val maxHistorySize: Int = DEFAULT_MAX_HISTORY_SIZE
) {

    private val undoStack = ArrayDeque<EditSnapshot>()
    private val redoStack = ArrayDeque<EditSnapshot>()
    private var lastTweakSnapshotMs: Long = 0L

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun push(snapshot: EditSnapshot) {
        if (undoStack.size >= maxHistorySize) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    fun pushCoalescedTweak(
        snapshot: EditSnapshot,
        nowMs: Long,
        windowMs: Long = DEFAULT_TWEAK_WINDOW_MS
    ) {
        if (nowMs - lastTweakSnapshotMs > windowMs) {
            push(snapshot)
        }
        lastTweakSnapshotMs = nowMs
    }

    fun resetTweakWindow() {
        lastTweakSnapshotMs = 0L
    }

    fun undo(currentSnapshot: EditSnapshot): EditSnapshot? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(currentSnapshot)
        lastTweakSnapshotMs = 0L
        return previous
    }

    fun redo(currentSnapshot: EditSnapshot): EditSnapshot? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(currentSnapshot)
        lastTweakSnapshotMs = 0L
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastTweakSnapshotMs = 0L
    }

    companion object {
        const val DEFAULT_MAX_HISTORY_SIZE = 30
        const val DEFAULT_TWEAK_WINDOW_MS = 600L
    }
}
