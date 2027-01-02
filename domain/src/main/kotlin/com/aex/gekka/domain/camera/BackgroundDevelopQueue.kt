package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DevelopResult(
    val savedUri: MediaUri?,
    val succeeded: Boolean,
    val error: Throwable? = null
)

/**
 * Bounded serial background develop queue (`maxPendingJobs = 3` default per ADR-019):
 * - Releases the camera shutter immediately after raw Camera2 JPEG acquisition while GPU grading,
 *   Date Stamp, Signature Frame, and MediaStore persistence execute serially in the background.
 * - Uses `CoroutineStart.ATOMIC` + `NonCancellable` around `serialMutex.withLock` so accepted
 *   photos always flush safely and never leak `inFlightCount` if the host scope cancels.
 * - Uses [runSuspendCatching] so fatal JVM [Error]s propagate rather than being swallowed.
 * - Synchronizes in-flight counter & `_pendingCount` under [countLock] so progress rings never race.
 */
class BackgroundDevelopQueue(
    private val scope: CoroutineScope,
    maxPendingJobs: Int = DEFAULT_MAX_PENDING_JOBS,
    private val workerDispatcher: CoroutineDispatcher
) {
    private val safeMaxJobs = maxPendingJobs.coerceIn(1, MAX_PENDING_JOBS_CAP)
    private val countLock = Any()
    private var inFlightCount = 0
    private val serialMutex = Mutex()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _results = MutableSharedFlow<DevelopResult>(
        extraBufferCapacity = maxOf(8, safeMaxJobs * 2)
    )
    val results: SharedFlow<DevelopResult> = _results.asSharedFlow()

    @Suppress("UnnecessaryOptInAnnotation")
    @OptIn(DelicateCoroutinesApi::class)
    fun tryEnqueue(developBlock: suspend () -> MediaUri?): Boolean {
        synchronized(countLock) {
            if (!scope.isActive || inFlightCount >= safeMaxJobs) return false
            inFlightCount++
            _pendingCount.value = inFlightCount
        }

        scope.launch(context = workerDispatcher, start = CoroutineStart.ATOMIC) {
            var savedUri: MediaUri? = null
            var failure: Throwable? = null
            try {
                val outcome = withContext(NonCancellable) {
                    serialMutex.withLock {
                        runSuspendCatching { developBlock() }
                    }
                }
                savedUri = outcome.getOrNull()
                failure = outcome.exceptionOrNull()
            } finally {
                synchronized(countLock) {
                    inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
                    _pendingCount.value = inFlightCount
                }
                _results.tryEmit(
                    DevelopResult(
                        savedUri = savedUri,
                        succeeded = savedUri != null,
                        error = failure
                    )
                )
            }
        }
        return true
    }

    companion object {
        const val DEFAULT_MAX_PENDING_JOBS: Int = 3
        const val MAX_PENDING_JOBS_CAP: Int = 8
    }
}
