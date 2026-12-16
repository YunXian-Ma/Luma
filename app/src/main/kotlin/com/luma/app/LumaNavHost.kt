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
import androidx.compose.ui.platform.LocalResources
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.luma.core.designsystem.LocalLumaToast
import com.luma.feature.camera.CameraScreen
import kotlinx.coroutines.launch

/** 顶层路由常量，隔离相机取景器与图库功能区。 */
private object Routes {
    const val CAMERA = "camera"
    const val LIBRARY = "library"
}

/** 外层顶层导航宿主，使相机页面与图库区的标签页及详情返回栈保持相互独立。 */
@Composable
fun LumaNavHost(app: LumaApplication, onChrome: (lightStatusBar: Boolean, lightNavigationBar: Boolean) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.CAMERA
    SideEffect {
        // 图库区内部由 LibraryNavHost 细粒度控制状态栏/导航栏深浅色，此处仅在非图库路由时同步
        if (route != Routes.LIBRARY) {
            val light = route != Routes.CAMERA
            onChrome(light, light)
        }
    }

    val resources = LocalResources.current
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
                    preferences = preferences,
                    onUpdatePreferences = { update ->
                        scope.launch {
                            if (!app.preferences.updateCapture(update)) toast.show(resources.getString(R.string.preferences_save_failed))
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
                    onChrome = onChrome,
                )
            }
        }
    }
}
