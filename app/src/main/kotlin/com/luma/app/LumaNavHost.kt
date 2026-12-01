package com.luma.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.luma.core.designsystem.LocalLumaToast
import com.luma.feature.camera.CameraScreen
import com.luma.feature.camera.create.CreateAiCameraScreen
import com.luma.feature.gallery.CameraCreationChoiceScreen
import com.luma.feature.gallery.CreateCameraScreen
import kotlinx.coroutines.launch

private object Routes {
    const val CAMERA = "camera"
    const val LIBRARY = "library"
    const val CREATE_CAMERA = "create-camera"
    const val CREATE_CAMERA_AI = "create-camera-ai"
    const val CREATE_CAMERA_STICKER = "create-camera-sticker"
}

/** The outer navigation keeps the camera independent from the library's tab and detail stack. */
@Composable
fun LumaNavHost(app: LumaApplication, onChrome: (lightStatusBar: Boolean, lightNavigationBar: Boolean) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.CAMERA
    SideEffect {
        if (route != Routes.LIBRARY) {
            val light = route != Routes.CAMERA
            onChrome(light, light)
        }
    }

    val context = LocalContext.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.CAMERA,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            composable(Routes.CAMERA) {
                val preferences by app.preferences.capture.collectAsState()
                CameraScreen(
                    graph = app,
                    onOpenGallery = { nav.navigate(Routes.LIBRARY) },
                    onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
                    preferences = preferences,
                    onUpdatePreferences = { update ->
                        scope.launch {
                            if (!app.preferences.updateCapture(update)) toast.show(context.getString(R.string.preferences_save_failed))
                        }
                    },
                )
            }
            composable(Routes.LIBRARY) {
                LibraryNavHost(
                    app = app,
                    onBackToCamera = {
                        if (!nav.popBackStack()) nav.navigate(Routes.CAMERA) { launchSingleTop = true }
                    },
                    onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
                    onChrome = onChrome,
                )
            }
            composable(Routes.CREATE_CAMERA) {
                CameraCreationChoiceScreen(
                    onBack = { nav.popBackStack() },
                    onCreateAi = { nav.navigate(Routes.CREATE_CAMERA_AI) },
                    onCreateSticker = { nav.navigate(Routes.CREATE_CAMERA_STICKER) },
                )
            }
            composable(Routes.CREATE_CAMERA_AI) {
                CreateAiCameraScreen(
                    app,
                    onBack = { nav.popBackStack() },
                    onCreated = { nav.popBackStack(Routes.CREATE_CAMERA, inclusive = true) },
                )
            }
            composable(Routes.CREATE_CAMERA_STICKER) {
                CreateCameraScreen(
                    app,
                    onBack = { nav.popBackStack() },
                    onCreated = { nav.popBackStack(Routes.CREATE_CAMERA, inclusive = true) },
                )
            }
        }
    }
}
