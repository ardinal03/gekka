package com.aex.gekka.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.aex.gekka.domain.repository.PermissionStateStore
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Jetpack DataStore backed [PermissionStateStore] with [ReplaceFileCorruptionHandler], shared
 * `@ApplicationScope`, and an in-memory cache for zero-I/O main-thread checks.
 */
internal class PermissionStateDataStore(
    context: Context,
    private val appScope: CoroutineScope
) : PermissionStateStore {

    private val appContext = context.applicationContext
    private val requestedCache = ConcurrentHashMap<String, Boolean>()

    private val dataStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { err ->
                Timber.w(err, "Permission DataStore corrupted; resetting to empty")
                emptyPreferences()
            },
            migrations = listOf(SharedPreferencesMigration(appContext, PREFS_NAME)),
            scope = appScope,
            produceFile = { appContext.preferencesDataStoreFile(PREFS_NAME) }
        )
    }

    override suspend fun preload() {
        runSuspendCatching {
            val prefs = dataStore.data.first()
            prefs.asMap().forEach { (key, value) ->
                if (key.name.startsWith(PREFIX_REQUESTED) && value is Boolean) {
                    requestedCache[key.name.removePrefix(PREFIX_REQUESTED)] = value
                }
            }
        }.onFailure { err ->
            Timber.w(err, "Failed to preload permission request state")
        }
    }

    override fun wasRequested(permission: String): Boolean {
        dataStore
        return requestedCache[permission] == true
    }

    override fun markRequested(permission: String) {
        requestedCache[permission] = true
        appScope.launch {
            runSuspendCatching {
                dataStore.edit { prefs ->
                    prefs[booleanPreferencesKey(PREFIX_REQUESTED + permission)] = true
                }
            }.onFailure { err ->
                Timber.w(err, "Failed to persist requested permission state")
            }
        }
    }

    private companion object {
        private const val PREFS_NAME = "gekka_permissions"
        private const val PREFIX_REQUESTED = "requested_"
    }
}
