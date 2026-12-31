package com.aex.gekka

import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.net.Uri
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

/**
 * Lightweight exported entry router for external Share/Edit intents (`ACTION_SEND`, `ACTION_EDIT`
 * for shared photos) and the `Edit Foto` Home Screen Shortcut.
 *
 * Uses zero storage permissions — strictly propagates `FLAG_GRANT_READ_URI_PERMISSION` + `ClipData`
 * directly to Gekka's internal `EditorActivity`.
 */
class ShareEntryActivity : ComponentActivity() {

    private val pickSingleForEditor = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            launchEditor(uri)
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
                val launched = runCatching {
                    pickSingleForEditor.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                    true
                }.getOrDefault(false)
                if (!launched) {
                    Toast.makeText(this, R.string.share_open_failed, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            return
        }

        val incomingUri = extractIncomingUri(intent)
        if (incomingUri != null) {
            if (isVideoUri(incomingUri, intent?.type)) {
                launchVideoGallery(incomingUri)
            } else {
                launchEditor(incomingUri)
            }
        } else {
            Toast.makeText(this, R.string.share_open_failed, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private fun isVideoUri(uri: Uri, intentMime: String?): Boolean {
        val resolved = runCatching { contentResolver.getType(uri) }.getOrNull() ?: intentMime.orEmpty()
        return resolved.startsWith("video/", ignoreCase = true) ||
            uri.toString().contains("/video/", ignoreCase = true)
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
        startActivity(target)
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
        startActivity(target)
    }

    private fun extractIncomingUri(src: Intent?): Uri? {
        if (src == null) return null
        val candidate = when (src.action) {
            Intent.ACTION_EDIT -> src.data ?: getParcelableUri(src, Intent.EXTRA_STREAM)
            Intent.ACTION_SEND -> getParcelableUri(src, Intent.EXTRA_STREAM) ?: src.data
            else -> null
        } ?: src.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        // Strictly allow content:// URIs only (rejects file:// path traversal against private files)
        return candidate?.takeIf { it.scheme.equals("content", ignoreCase = true) }
    }

    private fun getParcelableUri(src: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            src.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            src.getParcelableExtra(key)
        }

    companion object {
        const val ACTION_SHORTCUT_PICK_EDIT = "com.aex.gekka.action.SHORTCUT_PICK_EDIT"
    }
}
