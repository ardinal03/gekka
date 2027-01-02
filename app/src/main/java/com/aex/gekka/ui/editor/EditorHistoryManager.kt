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

internal enum class CoalesceChannel {
    TWEAK,
    STRAIGHTEN
}

/**
 * Bounded undo/redo history stack for the Gallery Re-Preset Studio.
 */
internal class EditorHistoryManager(
    private val maxHistorySize: Int = DEFAULT_MAX_HISTORY_SIZE
) {

    private val undoStack = ArrayDeque<EditSnapshot>()
    private val redoStack = ArrayDeque<EditSnapshot>()
    private val lastChannelSnapshotMs = mutableMapOf<CoalesceChannel, Long>()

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
        windowMs: Long = DEFAULT_TWEAK_WINDOW_MS,
        channel: CoalesceChannel = CoalesceChannel.TWEAK
    ) {
        val lastMs = lastChannelSnapshotMs[channel] ?: Long.MIN_VALUE
        if (lastMs == Long.MIN_VALUE || (nowMs - lastMs) > windowMs) {
            push(snapshot)
        }
        lastChannelSnapshotMs[channel] = nowMs
    }

    fun resetTweakWindow() {
        lastChannelSnapshotMs.clear()
    }

    fun undo(currentSnapshot: EditSnapshot): EditSnapshot? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(currentSnapshot)
        lastChannelSnapshotMs.clear()
        return previous
    }

    fun redo(currentSnapshot: EditSnapshot): EditSnapshot? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(currentSnapshot)
        lastChannelSnapshotMs.clear()
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastChannelSnapshotMs.clear()
    }

    companion object {
        const val DEFAULT_MAX_HISTORY_SIZE = 30
        const val DEFAULT_TWEAK_WINDOW_MS = 600L
    }
}
