package com.aex.gekka.ui.camera

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStoreFile
import com.aex.gekka.domain.util.rethrowIfCancellation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Persisted runtime-permission tracker backed by Jetpack DataStore with an in-memory cache so
 * synchronous Compose checks remain zero-I/O on the main thread while surviving cold kills.
 */
internal object PermissionStateHelper {

    private const val PREFS_NAME = "gekka_permissions"
    private const val PREFIX_REQUESTED = "requested_"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestedCache = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var dataStoreInstance: DataStore<Preferences>? = null

    private fun getOrCreateStore(context: Context): DataStore<Preferences> {
        dataStoreInstance?.let { return it }
        return synchronized(this) {
            dataStoreInstance ?: PreferenceDataStoreFactory.create(
                migrations = listOf(SharedPreferencesMigration(context.applicationContext, PREFS_NAME)),
                scope = ioScope
            ) {
                context.applicationContext.preferencesDataStoreFile(PREFS_NAME)
            }.also { dataStoreInstance = it }
        }
    }

    suspend fun preload(context: Context) {
        try {
            val prefs = getOrCreateStore(context).data.first()
            prefs.asMap().forEach { (key, value) ->
                if (key.name.startsWith(PREFIX_REQUESTED) && value is Boolean) {
                    requestedCache[key.name.removePrefix(PREFIX_REQUESTED)] = value
                }
            }
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Timber.w(e, "Failed to preload permission request state")
        }
    }

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun wasRequested(context: Context, permission: String): Boolean {
        getOrCreateStore(context)
        return requestedCache[permission] == true
    }

    fun markRequested(context: Context, permission: String) {
        requestedCache[permission] = true
        val store = getOrCreateStore(context)
        ioScope.launch {
            try {
                store.edit { prefs ->
                    prefs[booleanPreferencesKey(PREFIX_REQUESTED + permission)] = true
                }
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                Timber.w(e, "Failed to persist requested permission state for %s", permission)
            }
        }
    }

    fun isPermanentlyDenied(context: Context, permission: String): Boolean {
        if (isGranted(context, permission)) return false
        if (!wasRequested(context, permission)) return false
        val activity = context.findActivity() ?: return true
        return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.w(e, "No App Settings handler available")
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
