package com.aex.gekka.data.local

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates optimistic [AppSettings] [StateFlow] updates with a strict FIFO DataStore write
 * queue, rolling back / resyncing `_settings` if a DataStore write fails.
 */
internal class SettingsSyncCoordinator(
    private val settingsDataStore: GekkaSettingsDataStore,
    ioScope: CoroutineScope
) {
    private sealed interface QueueOp {
        data class Transform(val fn: (AppSettings) -> AppSettings) : QueueOp
        data class Sync(val ack: CompletableDeferred<Unit>) : QueueOp
    }

    private val settingsLock = Any()
    private val pendingWrites = AtomicInteger(0)
    private val queue = Channel<QueueOp>(Channel.UNLIMITED)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        ioScope.launch {
            settingsDataStore.settingsFlow.collect { latest ->
                synchronized(settingsLock) {
                    if (pendingWrites.get() == 0) {
                        _settings.value = latest
                    }
                }
            }
        }
        ioScope.launch {
            for (op in queue) {
                when (op) {
                    is QueueOp.Transform -> processTransform(op)
                    is QueueOp.Sync -> op.ack.complete(Unit)
                }
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(settingsLock) {
            val sendResult = queue.trySend(QueueOp.Transform(transform))
            if (sendResult.isSuccess) {
                pendingWrites.incrementAndGet()
                _settings.value = transform(_settings.value)
            } else {
                Timber.w("Settings queue closed; ignoring settings update")
            }
        }
    }

    suspend fun awaitSync() {
        val ack = CompletableDeferred<Unit>()
        queue.send(QueueOp.Sync(ack))
        ack.await()
        val latest = settingsDataStore.settingsFlow.first()
        synchronized(settingsLock) {
            if (pendingWrites.get() == 0) {
                _settings.value = latest
            }
        }
    }

    private suspend fun processTransform(op: QueueOp.Transform) {
        val persisted = runSuspendCatching { settingsDataStore.update(op.fn) }
            .onFailure { err -> Timber.w(err, "Failed to persist settings update to DataStore") }
            .getOrNull()
        val shouldResync = synchronized(settingsLock) {
            val remaining = pendingWrites.decrementAndGet().coerceAtLeast(0)
            if (persisted != null && remaining == 0) {
                _settings.value = persisted
                false
            } else {
                persisted == null && remaining == 0
            }
        }
        if (shouldResync) {
            val fallbackLatest = runSuspendCatching { settingsDataStore.settingsFlow.first() }
                .onFailure { err -> Timber.w(err, "Failed to resync settings after write error") }
                .getOrNull()
            if (fallbackLatest != null) {
                synchronized(settingsLock) {
                    if (pendingWrites.get() == 0) {
                        _settings.value = fallbackLatest
                    }
                }
            }
        }
    }
}
