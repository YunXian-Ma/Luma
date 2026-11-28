package com.luma.app

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luma.core.model.album.AlbumRef
import com.luma.feature.camera.CameraScreen
import com.luma.feature.gallery.CreateCameraScreen
import com.luma.feature.gallery.GalleryScreen
import com.luma.feature.gallery.album.AlbumScreen
import com.luma.feature.gallery.set.PhotoSetScreen
import com.luma.feature.settings.AppInfoSheet

private object Routes {
    const val CAMERA = "camera"
    const val GALLERY = "gallery"
    const val CREATE_CAMERA = "create-camera"
    const val APP_INFO = "app-info"
    const val ALBUM = "album/{ref}"
    const val SET = "set/{id}"

    fun album(ref: AlbumRef) = "album/${ref.routeArg()}"

    fun set(id: Long) = "set/$id"
}

/** All navigation lives here; feature modules only receive callbacks. */
@Composable
fun LumaNavHost(app: LumaApplication) {
    val nav = rememberNavController()

    NavHost(nav, startDestination = Routes.CAMERA) {
        composable(Routes.CAMERA) {
            CameraScreen(
                graph = app,
                onOpenGallery = { nav.navigate(Routes.GALLERY) },
                onOpenAppInfo = { nav.navigate(Routes.APP_INFO) },
                onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
            )
        }
        dialog(Routes.APP_INFO) {
            AppInfoSheet(onClose = { nav.popBackStack() })
        }
        composable(Routes.GALLERY) {
            GalleryScreen(graph = app, onBack = { nav.popBackStack() }, onOpenAlbum = { nav.navigate(Routes.album(it)) })
        }
        composable(Routes.ALBUM, arguments = listOf(navArgument("ref") { type = NavType.StringType })) { entry ->
            AlbumScreen(
                graph = app,
                ref = AlbumRef.parse(entry.arguments?.getString("ref")),
                onBack = { nav.popBackStack() },
                onOpenSet = { nav.navigate(Routes.set(it)) },
            )
        }
        composable(Routes.SET, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            PhotoSetScreen(
                graph = app,
                setId = entry.arguments!!.getLong("id"),
                onBack = { nav.popBackStack() },
                onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
            )
        }
        composable(Routes.CREATE_CAMERA) {
            CreateCameraScreen(app, onBack = { nav.popBackStack() }, onCreated = { nav.popBackStack() })
        }
    }
}
