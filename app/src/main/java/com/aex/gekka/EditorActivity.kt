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
import com.aex.gekka.ui.editor.GalleryEditorViewModel
import com.aex.gekka.ui.editor.PhotoEditorScreen
import com.aex.gekka.ui.theme.ExternalSaveCompleteOverlay
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Dedicated full-screen opaque AMOLED `#000000` Activity for Gekka Photo Re-Preset Studio.
 * Supports both in-app Gallery launch (returns `RESULT_OK` URI) and external Share / Shortcut
 * launch (displays post-save `Bagikan` / `Selesai` overlay).
 */
class EditorActivity : ComponentActivity() {

    private lateinit var fromExternalShareState: androidx.compose.runtime.MutableState<Boolean>

    private val editorViewModel: GalleryEditorViewModel by lazy {
        val container = (application as GekkaApplication).container
        val sourceUri = MediaUri(intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty())
        val seeded = container.consumeEditorPreviewSeed(sourceUri)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createGalleryEditorViewModel(
                    sourceUri = sourceUri,
                    initialThumbnail = seeded?.first,
                    startInEditMode = true,
                    initialSeedIsFullPreview = seeded?.second == true
                ) as T
        }
        ViewModelProvider(this, factory)[GalleryEditorViewModel::class.java]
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

        val initialFromExternal = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        fromExternalShareState = mutableStateOf(initialFromExternal)
        val viewModel = editorViewModel

        setContent {
            GekkaTheme {
                var externalSavedUri by remember { mutableStateOf<MediaUri?>(null) }
                val fromExternal = fromExternalShareState.value
                Box(modifier = Modifier.fillMaxSize()) {
                    PhotoEditorScreen(
                        viewModel = viewModel,
                        onPhotoExported = { exportedUri ->
                            if (fromExternal) {
                                externalSavedUri = exportedUri
                            } else {
                                val data = Intent().putExtra(EXTRA_EXPORTED_URI, exportedUri.value)
                                setResult(Activity.RESULT_OK, data)
                                finish()
                            }
                        },
                        onCloseEditor = { finish() }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newUriStr = intent.getStringExtra(EXTRA_SOURCE_URI)
        if (!newUriStr.isNullOrBlank()) {
            if (::fromExternalShareState.isInitialized) {
                fromExternalShareState.value = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
            }
            editorViewModel.loadNewSourcePhoto(MediaUri(newUriStr))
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
        private const val EXTRA_SOURCE_URI = "com.aex.gekka.EXTRA_EDITOR_SOURCE_URI"
        private const val EXTRA_FROM_EXTERNAL_SHARE = "com.aex.gekka.EXTRA_EDITOR_FROM_EXTERNAL"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_EDITOR_EXPORTED_URI"

        fun createIntent(
            context: Context,
            sourceUri: MediaUri,
            fromExternalShare: Boolean = false
        ): Intent = Intent(context, EditorActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_SOURCE_URI, sourceUri.value)
            putExtra(EXTRA_FROM_EXTERNAL_SHARE, fromExternalShare)
        }
    }
}
