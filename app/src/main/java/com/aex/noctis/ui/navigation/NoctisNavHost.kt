package com.aex.noctis.ui.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

private val SheetEaseOut = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
private val SheetEaseIn = CubicBezierEasing(0.32f, 0.0f, 0.67f, 0.0f)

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
        // Keep CameraScreen 100% stationary (no alpha/scale on GLSurfaceView) so the opaque
        // Gallery Preview glides cleanly over it with zero hardware SurfaceView tearing.
        composable(
            route = NoctisRoutes.CAMERA,
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None }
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
                slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(durationMillis = 280, easing = SheetEaseOut)
                )
            },
            popExitTransition = {
                slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(durationMillis = 230, easing = SheetEaseIn)
                )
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
                        container.createGalleryEditorViewModel(
                            sourceUri = sourceUri,
                            initialThumbnail = cameraViewModel.peekCachedThumbnail(sourceUri)
                        ) as T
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
