package com.aex.gekka

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.editor.GalleryEditorViewModel
import com.aex.gekka.ui.editor.PhotoEditorScreen
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Dedicated full-screen opaque AMOLED `#000000` Activity for Gekka Photo Re-Preset Studio.
 * Completely decoupled from `GalleryActivity` Preview & translucent window lifecycle, receiving
 * a 1-shot in-RAM preview bitmap seed for instant Frame-0 display without flicker.
 */
class EditorActivity : ComponentActivity() {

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

        val viewModel = editorViewModel

        setContent {
            GekkaTheme {
                PhotoEditorScreen(
                    viewModel = viewModel,
                    onPhotoExported = { exportedUri ->
                        val data = Intent().putExtra(EXTRA_EXPORTED_URI, exportedUri.value)
                        setResult(Activity.RESULT_OK, data)
                        finish()
                    },
                    onCloseEditor = { finish() }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_SOURCE_URI = "com.aex.gekka.EXTRA_EDITOR_SOURCE_URI"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_EDITOR_EXPORTED_URI"

        fun createIntent(context: Context, sourceUri: MediaUri): Intent =
            Intent(context, EditorActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_SOURCE_URI, sourceUri.value)
            }
    }
}
