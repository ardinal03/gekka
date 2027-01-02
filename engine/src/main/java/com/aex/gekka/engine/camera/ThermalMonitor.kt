package com.aex.gekka.engine.camera

import android.content.Context
import android.os.PowerManager
import com.aex.gekka.domain.model.ThermalLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight Android 12+ [PowerManager.OnThermalStatusChangedListener] wrapper exposing
 * coarse device thermal state as a `:domain` [ThermalLevel] StateFlow.
 */
@Singleton
class ThermalMonitor @Inject constructor(
    @ApplicationContext context: Context
) {

    private val powerManager: PowerManager? =
        context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val _thermalLevel = MutableStateFlow(ThermalLevel.NORMAL)
    val thermalLevel: StateFlow<ThermalLevel> = _thermalLevel.asStateFlow()

    @Volatile
    private var registered = false

    private val listener = PowerManager.OnThermalStatusChangedListener { status ->
        _thermalLevel.value = mapStatus(status)
    }

    @Synchronized
    fun start() {
        val pm = powerManager ?: return
        if (registered) return
        try {
            _thermalLevel.value = mapStatus(pm.currentThermalStatus)
            pm.addThermalStatusListener(listener)
            registered = true
        } catch (e: SecurityException) {
            Timber.d(e, "Thermal status listener restricted by OEM")
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Thermal status listener restricted by OEM")
        }
    }

    @Synchronized
    fun stop() {
        val pm = powerManager ?: return
        if (!registered) return
        try {
            pm.removeThermalStatusListener(listener)
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Best-effort thermal listener unregister")
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort thermal listener unregister")
        }
        registered = false
    }

    private fun mapStatus(status: Int): ThermalLevel = when {
        status >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
        status >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
        else -> ThermalLevel.NORMAL
    }
}
