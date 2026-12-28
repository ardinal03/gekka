package com.aex.noctis.engine.camera

import android.content.Context
import android.os.PowerManager
import com.aex.noctis.domain.model.ThermalLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight Android 12+ [PowerManager.OnThermalStatusChangedListener] wrapper exposing
 * coarse device thermal state as a `:domain` [ThermalLevel] StateFlow.
 */
class ThermalMonitor(context: Context) {

    private val powerManager: PowerManager? =
        context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val _thermalLevel = MutableStateFlow(ThermalLevel.NORMAL)
    val thermalLevel: StateFlow<ThermalLevel> = _thermalLevel.asStateFlow()

    @Volatile
    private var registered = false

    private val listener = PowerManager.OnThermalStatusChangedListener { status ->
        _thermalLevel.value = mapStatus(status)
    }

    fun start() {
        val pm = powerManager ?: return
        if (registered) return
        runCatching {
            _thermalLevel.value = mapStatus(pm.currentThermalStatus)
            pm.addThermalStatusListener(listener)
            registered = true
        }
    }

    fun stop() {
        val pm = powerManager ?: return
        if (!registered) return
        runCatching {
            pm.removeThermalStatusListener(listener)
        }
        registered = false
    }

    private fun mapStatus(status: Int): ThermalLevel = when {
        status >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
        status >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
        else -> ThermalLevel.NORMAL
    }
}
