package com.aex.gekka.domain.repository

/**
 * Persists runtime-permission request history across cold kills while keeping synchronous Compose
 * reads zero-I/O on the main thread.
 */
interface PermissionStateStore {
    suspend fun preload()
    fun wasRequested(permission: String): Boolean
    fun markRequested(permission: String)
}
