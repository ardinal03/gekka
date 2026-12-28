package com.aex.noctis

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.editor.GalleryEditorScreen
import com.aex.noctis.ui.editor.GalleryEditorViewModel
import com.aex.noctis.ui.theme.NoctisTheme

/**
 * Dedicated Activity for Noctis Gallery Preview Carousel & Re-Preset Studio.
 * Hosting Gallery in its own window lets Android SurfaceFlinger run native 120Hz
 * Activity transitions & Predictive Back cleanly over MainActivity's camera GLSurfaceView.
 */
class GalleryActivity : ComponentActivity() {

    private val editorViewModel: GalleryEditorViewModel by lazy {
        val container = (application as NoctisApplication).container
        val sourceUri = MediaUri(intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty())
        val initialThumbnail = container.consumeGallerySeed(sourceUri)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createGalleryEditorViewModel(
                    sourceUri = sourceUri,
                    initialThumbnail = initialThumbnail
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

        val viewModel = editorViewModel

        setContent {
            NoctisTheme {
                GalleryEditorScreen(
                    viewModel = viewModel,
                    onNavigateBack = { finish() }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_SOURCE_URI = "com.aex.noctis.EXTRA_SOURCE_URI"

        fun createIntent(context: Context, sourceUri: MediaUri): Intent =
            Intent(context, GalleryActivity::class.java).apply {
                putExtra(EXTRA_SOURCE_URI, sourceUri.value)
            }
    }
}
