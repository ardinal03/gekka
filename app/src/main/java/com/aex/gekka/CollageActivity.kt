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
import com.aex.gekka.ui.collage.CollageScreen
import com.aex.gekka.ui.collage.CollageViewModel
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Dedicated opaque AMOLED `#000000` Activity for Gekka's Editorial Diptych & Triptych Collage Studio.
 */
class CollageActivity : ComponentActivity() {

    private val collageViewModel: CollageViewModel by lazy {
        val container = (application as GekkaApplication).container
        val initialUri = intent.getStringExtra(EXTRA_INITIAL_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let(::MediaUri)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createCollageViewModel(initialSlotUri = initialUri) as T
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

        val viewModel = collageViewModel
        setContent {
            GekkaTheme {
                CollageScreen(
                    viewModel = viewModel,
                    onCollageExported = { exportedUri ->
                        val data = Intent().putExtra(EXTRA_EXPORTED_URI, exportedUri.value)
                        setResult(Activity.RESULT_OK, data)
                        finish()
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_INITIAL_URI = "com.aex.gekka.EXTRA_COLLAGE_INITIAL_URI"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_COLLAGE_EXPORTED_URI"

        fun createIntent(context: Context, initialUri: MediaUri?): Intent =
            Intent(context, CollageActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                initialUri?.value?.takeIf { it.isNotBlank() }?.let {
                    putExtra(EXTRA_INITIAL_URI, it)
                }
            }
    }
}
