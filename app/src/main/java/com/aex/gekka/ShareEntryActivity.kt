package com.aex.gekka

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.BadParcelableException
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.aex.gekka.domain.model.MediaUri
import timber.log.Timber

/**
 * Lightweight exported entry router for external Share/Edit intents (`ACTION_SEND`, `ACTION_EDIT`
 * for shared photos) and the `Edit Foto` Home Screen Shortcut.
 *
 * Uses zero storage permissions — strictly validates incoming `content://` URIs via
 * [ShareUriValidator] and propagates `FLAG_GRANT_READ_URI_PERMISSION` + `ClipData`
 * directly to Gekka's internal `EditorActivity` or `GalleryActivity`.
 */
class ShareEntryActivity : ComponentActivity() {

    private val pickSingleForEditor = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            when (val result = ShareUriValidator.validate(this, uri)) {
                is ShareUriValidator.ValidationResult.Valid -> launchEditor(result.uri)
                ShareUriValidator.ValidationResult.Invalid -> showOpenFailedToast()
            }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        if (intent?.action == ACTION_SHORTCUT_PICK_EDIT) {
            if (savedInstanceState == null) {
                try {
                    pickSingleForEditor.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (e: ActivityNotFoundException) {
                    Timber.w(e, "Photo picker unavailable for shortcut edit")
                    showOpenFailedToast()
                    finish()
                } catch (e: SecurityException) {
                    Timber.w(e, "Photo picker blocked for shortcut edit")
                    showOpenFailedToast()
                    finish()
                }
            }
            return
        }

        val incomingUri = extractIncomingUri(intent)
        val validation = incomingUri?.let { ShareUriValidator.validate(this, it) }
        if (validation is ShareUriValidator.ValidationResult.Valid) {
            if (validation.isVideo) {
                launchVideoGallery(validation.uri)
            } else {
                launchEditor(validation.uri)
            }
        } else {
            showOpenFailedToast()
        }
        finish()
    }

    private fun launchVideoGallery(uri: Uri) {
        val target = GalleryActivity.createIntent(
            context = this,
            sourceUri = MediaUri(uri.toString()),
            fromExternalShare = true
        ).apply {
            clipData = ClipData.newRawUri("gekka_shared_video", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startTargetSafely(target)
    }

    private fun launchEditor(uri: Uri) {
        val target = EditorActivity.createIntent(
            context = this,
            sourceUri = MediaUri(uri.toString()),
            fromExternalShare = true
        ).apply {
            clipData = ClipData.newRawUri("gekka_shared", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startTargetSafely(target)
    }

    private fun startTargetSafely(target: Intent) {
        try {
            startActivity(target)
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied launching target activity from share entry")
            showOpenFailedToast()
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "Target activity not found from share entry")
            showOpenFailedToast()
        }
    }

    private fun showOpenFailedToast() {
        Toast.makeText(this, R.string.share_open_failed, Toast.LENGTH_SHORT).show()
    }

    private fun extractIncomingUri(src: Intent?): Uri? {
        if (src == null) return null
        val candidate = when (src.action) {
            Intent.ACTION_EDIT -> src.data ?: getParcelableUri(src, Intent.EXTRA_STREAM)
            Intent.ACTION_SEND -> getParcelableUri(src, Intent.EXTRA_STREAM) ?: src.data
            else -> null
        } ?: try {
            src.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed reading incoming ClipData URI")
            null
        }
        return candidate?.takeIf { it.scheme.equals("content", ignoreCase = true) }
    }

    private fun getParcelableUri(src: Intent, key: String): Uri? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            src.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            src.getParcelableExtra(key)
        }
    } catch (e: BadParcelableException) {
        Timber.w(e, "Malformed parcelable extra in incoming share intent")
        null
    } catch (e: RuntimeException) {
        Timber.w(e, "Failed reading parcelable extra from incoming share intent")
        null
    }

    companion object {
        const val ACTION_SHORTCUT_PICK_EDIT = "com.aex.gekka.action.SHORTCUT_PICK_EDIT"
    }
}
