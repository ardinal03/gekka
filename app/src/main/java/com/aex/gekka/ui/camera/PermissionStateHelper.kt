package com.aex.gekka.ui.camera

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.aex.gekka.domain.repository.PermissionStateStore
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Runtime-permission tracker delegating persistence to `:domain`'s [PermissionStateStore]
 * (backed by `:data`'s DataStore with corruption recovery) while keeping an in-memory fallback
 * for unit tests that run before [bindStore].
 */
internal object PermissionStateHelper {

    @Volatile
    private var store: PermissionStateStore? = null

    private val fallbackCache = ConcurrentHashMap<String, Boolean>()

    fun bindStore(permissionStateStore: PermissionStateStore) {
        store = permissionStateStore
    }

    suspend fun preload(context: Context) {
        val activeStore = store
        if (activeStore != null) {
            activeStore.preload()
        } else {
            Timber.d("PermissionStateHelper.preload skipped before store binding (%s)", context.packageName)
        }
    }

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun wasRequested(context: Context, permission: String): Boolean =
        store?.wasRequested(permission) ?: (fallbackCache[permission] == true)

    fun markRequested(context: Context, permission: String) {
        fallbackCache[permission] = true
        store?.markRequested(permission)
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
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No App Settings handler available")
        } catch (e: SecurityException) {
            Timber.w(e, "Blocked from launching App Settings")
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
