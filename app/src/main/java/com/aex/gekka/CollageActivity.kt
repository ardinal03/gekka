package com.aex.gekka

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.collage.CollageScreen
import com.aex.gekka.ui.collage.CollageViewModel
import com.aex.gekka.ui.theme.ExternalSaveCompleteOverlay
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Dedicated opaque AMOLED `#000000` Activity for Gekka's Editorial Diptych & Triptych Collage Studio.
 * Supports seeding 1–3 photos (from Gallery or external Share intents) and external post-save Share/Done.
 */
class CollageActivity : ComponentActivity() {

    private val collageViewModel: CollageViewModel by lazy {
        val container = (application as GekkaApplication).container
        val multiUris = intent.getStringArrayListExtra(EXTRA_INITIAL_URIS)
            .orEmpty()
            .filter { it.isNotBlank() }
            .map(::MediaUri)
        val legacySingle = intent.getStringExtra(EXTRA_INITIAL_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let(::MediaUri)
        val seededUris = if (multiUris.isNotEmpty()) multiUris else listOfNotNull(legacySingle)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createCollageViewModel(initialSlotUris = seededUris) as T
        }
        ViewModelProvider(this, factory)[CollageViewModel::class.java]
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

        val fromExternal = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        val viewModel = collageViewModel

        setContent {
            GekkaTheme {
                var externalSavedUri by remember { mutableStateOf<MediaUri?>(null) }
                Box(modifier = Modifier.fillMaxSize()) {
                    CollageScreen(
                        viewModel = viewModel,
                        onCollageExported = { exportedUri ->
                            if (fromExternal) {
                                externalSavedUri = exportedUri
                            } else {
                                val data = Intent().putExtra(EXTRA_EXPORTED_URI, exportedUri.value)
                                setResult(Activity.RESULT_OK, data)
                                finish()
                            }
                        },
                        onClose = { finish() }
                    )

                    externalSavedUri?.let { saved ->
                        ExternalSaveCompleteOverlay(
                            onShare = { shareSingleImage(saved) },
                            onDone = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun shareSingleImage(mediaUri: MediaUri) {
        val uri = mediaUri.value.toUri()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = GekkaConstants.Storage.MIME_JPEG
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(shareIntent, null))
        } catch (_: Exception) {
            // No share target available
        }
    }

    companion object {
        private const val EXTRA_INITIAL_URI = "com.aex.gekka.EXTRA_COLLAGE_INITIAL_URI"
        private const val EXTRA_INITIAL_URIS = "com.aex.gekka.EXTRA_COLLAGE_INITIAL_URIS"
        private const val EXTRA_FROM_EXTERNAL_SHARE = "com.aex.gekka.EXTRA_COLLAGE_FROM_EXTERNAL"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_COLLAGE_EXPORTED_URI"

        fun createIntent(
            context: Context,
            initialUri: MediaUri?,
            fromExternalShare: Boolean = false
        ): Intent = createIntent(
            context = context,
            initialUris = listOfNotNull(initialUri),
            fromExternalShare = fromExternalShare
        )

        fun createIntent(
            context: Context,
            initialUris: List<MediaUri>,
            fromExternalShare: Boolean = false
        ): Intent = Intent(context, CollageActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val valid = initialUris.filter { it.value.isNotBlank() }
            if (valid.isNotEmpty()) {
                putExtra(EXTRA_INITIAL_URI, valid.first().value)
                putStringArrayListExtra(EXTRA_INITIAL_URIS, ArrayList(valid.map { it.value }))
            }
            putExtra(EXTRA_FROM_EXTERNAL_SHARE, fromExternalShare)
        }
    }
}
