package com.luma.app

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luma.core.model.work.WorkKind
import com.luma.feature.camera.CameraScreen
import com.luma.feature.gallery.CreateCameraScreen
import com.luma.feature.gallery.GalleryScreen
import com.luma.feature.gallery.OriginalDetailScreen
import com.luma.feature.reveal.RevealScreen
import com.luma.feature.settings.AppInfoSheet
import com.luma.feature.studio.gif.GifStudioScreen
import com.luma.feature.studio.splitter.SplitterScreen
import com.luma.feature.studio.video.VideoExtractScreen

private object Routes {
    const val CAMERA = "camera"
    const val GALLERY = "gallery"
    const val ORIGINAL = "original/{id}"
    const val REVEAL = "reveal/{id}"
    const val SPLITTER = "splitter"
    const val GIF = "gif"
    const val VIDEO = "video"
    const val CREATE_CAMERA = "create-camera"
    const val APP_INFO = "app-info"

    fun original(id: Long) = "original/$id"
    fun reveal(id: Long) = "reveal/$id"
}

/** All navigation lives here; feature modules only receive callbacks. */
@Composable
fun LumaNavHost(app: LumaApplication) {
    val nav = rememberNavController()
    val idArg = listOf(navArgument("id") { type = NavType.LongType })

    NavHost(nav, startDestination = Routes.CAMERA) {
        composable(Routes.CAMERA) {
            CameraScreen(
                graph = app,
                onOpenGallery = { nav.navigate(Routes.GALLERY) },
                onWorkReady = { nav.navigate(Routes.reveal(it)) },
                onOpenAppInfo = { nav.navigate(Routes.APP_INFO) },
            )
        }
        dialog(Routes.APP_INFO) {
            AppInfoSheet(onClose = { nav.popBackStack() })
        }
        composable(Routes.GALLERY) {
            GalleryScreen(
                graph = app,
                onBack = { nav.popBackStack() },
                onOpenOriginal = { nav.navigate(Routes.original(it)) },
                onOpenWork = { nav.navigate(Routes.reveal(it)) },
                onOpenSplitter = { nav.navigate(Routes.SPLITTER) },
                onOpenGif = { nav.navigate(Routes.GIF) },
                onOpenVideo = { nav.navigate(Routes.VIDEO) },
                onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
            )
        }
        composable(Routes.ORIGINAL, arguments = idArg) { entry ->
            OriginalDetailScreen(
                graph = app,
                assetId = entry.arguments!!.getLong("id"),
                onBack = { nav.popBackStack() },
                onOpenWork = { nav.navigate(Routes.reveal(it)) },
            )
        }
        composable(Routes.REVEAL, arguments = idArg) { entry ->
            RevealScreen(
                graph = app,
                workId = entry.arguments!!.getLong("id"),
                onClose = { nav.popBackStack() },
                onReedit = { w ->
                    nav.popBackStack()
                    when (w.work.kind) {
                        WorkKind.IMAGE_SPLIT -> nav.navigate(Routes.SPLITTER)
                        WorkKind.GIF -> nav.navigate(Routes.GIF)
                        WorkKind.VIDEO_FRAMES -> nav.navigate(Routes.VIDEO)
                        else -> Unit
                    }
                },
            )
        }
        composable(Routes.SPLITTER) {
            SplitterScreen(app, onBack = { nav.popBackStack() }, onCreated = { nav.navigate(Routes.reveal(it)) { popUpTo(Routes.SPLITTER) { inclusive = true } } })
        }
        composable(Routes.GIF) {
            GifStudioScreen(app, onBack = { nav.popBackStack() }, onCreated = { nav.navigate(Routes.reveal(it)) { popUpTo(Routes.GIF) { inclusive = true } } })
        }
        composable(Routes.VIDEO) {
            VideoExtractScreen(app, onBack = { nav.popBackStack() }, onCreated = { nav.navigate(Routes.reveal(it)) { popUpTo(Routes.VIDEO) { inclusive = true } } })
        }
        composable(Routes.CREATE_CAMERA) {
            CreateCameraScreen(app, onBack = { nav.popBackStack() }, onCreated = { nav.popBackStack() })
        }
    }
}
