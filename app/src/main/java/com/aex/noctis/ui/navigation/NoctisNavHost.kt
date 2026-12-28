package com.aex.noctis.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aex.noctis.di.NoctisAppContainer
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.camera.CameraScreen
import com.aex.noctis.ui.camera.CameraViewModel
import com.aex.noctis.ui.editor.GalleryEditorScreen
import com.aex.noctis.ui.editor.GalleryEditorViewModel
import com.aex.noctis.ui.settings.SettingsViewModel

private object NoctisRoutes {
    const val CAMERA = "camera"
    const val ARG_URI = "uri"
    const val EDITOR_PATTERN = "editor?uri={$ARG_URI}"

    fun editorRoute(uri: MediaUri): String = "editor?uri=${Uri.encode(uri.value)}"
}

private val FlagshipDecelerate = CubicBezierEasing(0.05f, 0.70f, 0.10f, 1.0f)
private val FlagshipAccelerate = CubicBezierEasing(0.30f, 0.0f, 0.80f, 0.15f)
// Anchors Gallery enter/exit bloom directly to the Camera bottom-left gallery thumbnail
private val GalleryThumbnailOrigin = TransformOrigin(0.14f, 0.90f)

@Composable
fun NoctisNavHost(
    container: NoctisAppContainer,
    cameraViewModel: CameraViewModel,
    onCameraRouteActiveChange: (Boolean) -> Unit = {}
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = NoctisRoutes.CAMERA
    ) {
        composable(
            route = NoctisRoutes.CAMERA,
            exitTransition = {
                scaleOut(
                    targetScale = 0.94f,
                    animationSpec = tween(durationMillis = 260, easing = FlagshipDecelerate)
                ) + fadeOut(animationSpec = tween(durationMillis = 190))
            },
            popEnterTransition = {
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(durationMillis = 260, easing = FlagshipDecelerate)
                ) + fadeIn(animationSpec = tween(durationMillis = 210))
            }
        ) { backStackEntry ->
            DisposableEffect(Unit) {
                onCameraRouteActiveChange(true)
                onDispose { onCameraRouteActiveChange(false) }
            }
            val settingsViewModel: SettingsViewModel = viewModel(
                viewModelStoreOwner = backStackEntry,
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        container.createSettingsViewModel() as T
                }
            )
            CameraScreen(
                viewModel = cameraViewModel,
                settingsViewModel = settingsViewModel,
                createViewfinderSurface = container::createViewfinderSurface,
                onOpenGalleryEditor = { mediaUri ->
                    navController.navigate(NoctisRoutes.editorRoute(mediaUri))
                }
            )
        }

        composable(
            route = NoctisRoutes.EDITOR_PATTERN,
            arguments = listOf(navArgument(NoctisRoutes.ARG_URI) { type = NavType.StringType }),
            enterTransition = {
                scaleIn(
                    initialScale = 0.82f,
                    transformOrigin = GalleryThumbnailOrigin,
                    animationSpec = tween(durationMillis = 300, easing = FlagshipDecelerate)
                ) + fadeIn(animationSpec = tween(durationMillis = 210))
            },
            popExitTransition = {
                scaleOut(
                    targetScale = 0.82f,
                    transformOrigin = GalleryThumbnailOrigin,
                    animationSpec = tween(durationMillis = 240, easing = FlagshipAccelerate)
                ) + fadeOut(animationSpec = tween(durationMillis = 200))
            }
        ) { backStackEntry ->
            // Navigation Compose already URL-decodes NavType.StringType arguments once;
            // do NOT call Uri.decode() a second time or encoded Samsung DocumentsProvider URIs break.
            val decodedUri = backStackEntry.arguments?.getString(NoctisRoutes.ARG_URI).orEmpty()
            val sourceUri = MediaUri(decodedUri)
            val editorViewModel: GalleryEditorViewModel = viewModel(
                viewModelStoreOwner = backStackEntry,
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        container.createGalleryEditorViewModel(sourceUri) as T
                }
            )
            GalleryEditorScreen(
                viewModel = editorViewModel,
                onNavigateBack = {
                    if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                        navController.popBackStack()
                    }
                }
            )
        }
    }
}
