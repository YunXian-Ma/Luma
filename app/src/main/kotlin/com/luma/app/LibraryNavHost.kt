package com.luma.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luma.app.navigation.LIBRARY_BAR_HEIGHT
import com.luma.app.navigation.LibraryBarItem
import com.luma.app.navigation.LibraryBottomBar
import com.luma.core.designsystem.GlassBackdrop
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LumaIcon
import com.luma.core.model.album.AlbumRef
import com.luma.feature.camera.CamerasScreen
import com.luma.feature.gallery.GalleryScreen
import com.luma.feature.gallery.MomentDetailScreen
import com.luma.feature.gallery.MomentsScreen
import com.luma.feature.gallery.album.AlbumScreen
import com.luma.feature.gallery.edit.PhotoEditorScreen
import com.luma.feature.gallery.set.PhotoSetScreen
import com.luma.feature.settings.ProfileScreen

/** 图库区内部路由常量与参数构造器。 */
private object LibraryRoutes {
    const val GALLERY = "gallery"
    const val CAMERAS = "cameras"
    const val MOMENTS = "moments"
    const val PROFILE = "profile"
    const val ALBUM = "album/{ref}"
    const val SET = "set/{id}?assetId={assetId}"
    const val EDIT = "edit/{setId}/{assetId}"
    const val MOMENT = "moment/{key}"

    /** 四个显示底部导航栏的一级根路由。 */
    val roots = setOf(CAMERAS, GALLERY, MOMENTS, PROFILE)

    fun album(ref: AlbumRef) = "album/${ref.routeArg()}"
    fun set(id: Long, assetId: Long? = null) =
        if (assetId == null) "set/$id" else "set/$id?assetId=$assetId"

    fun edit(setId: Long, assetId: Long) = "edit/$setId/$assetId"
    fun moment(key: String) = "moment/${Uri.encode(key)}"
}

/** 底部导航栏标签页配置列表（顺序决定左右排布）。 */
private val libraryTabs = listOf(
    LibraryBarItem(LibraryRoutes.CAMERAS, R.string.tab_cameras, LumaIcon.Camera),
    LibraryBarItem(LibraryRoutes.GALLERY, R.string.tab_gallery, LumaIcon.Gallery),
    LibraryBarItem(LibraryRoutes.MOMENTS, R.string.tab_moments, LumaIcon.Moments),
    LibraryBarItem(LibraryRoutes.PROFILE, R.string.tab_profile, LumaIcon.Person),
)

/**
 * 图库及应用内功能区导航宿主：管理相机管理、相册、瞬间、个人中心四个一级标签页，
 * 以及相册详情、组图浏览、图片编辑、瞬间详情等二级页面，并提供底部悬浮导航栏与底部安全区内边距。
 */
@Composable
fun LibraryNavHost(
    app: LumaApplication,
    onBackToCamera: () -> Unit,
    onChrome: (lightStatusBar: Boolean, lightNavigationBar: Boolean) -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val currentRoute = entry?.destination?.route
    val activeTab = libraryTabs.firstOrNull { it.route == currentRoute }
    val atLibraryRoot = currentRoute != null && currentRoute in LibraryRoutes.roots
    // 在任意一级标签页按系统返回键时直接回到取景器相机页
    BackHandler(enabled = atLibraryRoot, onBack = onBackToCamera)
    SideEffect { onChrome(atLibraryRoot, atLibraryRoot) }

    fun selectTab(next: LibraryBarItem) {
        val current = nav.currentDestination?.route
        if (next.route != current) {
            nav.navigate(next.route) {
                popUpTo(LibraryRoutes.GALLERY) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val showBar = atLibraryRoot && activeTab != null
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barInset = if (showBar) navInset + LIBRARY_BAR_HEIGHT + 16.dp else 0.dp
    GlassBackdrop {
        // 通过 CompositionLocal 向各子页面传递底部栏占用高度，避免列表最后一项被遮挡
        CompositionLocalProvider(LocalBottomBarInset provides barInset) {
            NavHost(
                navController = nav,
                startDestination = LibraryRoutes.GALLERY,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(LibraryRoutes.GALLERY) {
                    GalleryScreen(
                        graph = app,
                        onOpenAlbum = { nav.navigate(LibraryRoutes.album(it)) },
                    )
                }
                composable(LibraryRoutes.CAMERAS) { CamerasScreen(graph = app) }
                composable(LibraryRoutes.MOMENTS) {
                    MomentsScreen(
                        graph = app,
                        onOpenMoment = { nav.navigate(LibraryRoutes.moment(it)) },
                    )
                }
                composable(LibraryRoutes.PROFILE) { ProfileScreen(graph = app) }
                composable(
                    LibraryRoutes.ALBUM,
                    arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                ) { destination ->
                    AlbumScreen(
                        graph = app,
                        ref = AlbumRef.parse(destination.arguments?.getString("ref")),
                        onBack = { nav.popBackStack() },
                        onOpenSet = { nav.navigate(LibraryRoutes.set(it)) },
                    )
                }
                composable(
                    LibraryRoutes.SET,
                    arguments = listOf(
                        navArgument("id") { type = NavType.LongType },
                        navArgument("assetId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { destination ->
                    PhotoSetScreen(
                        graph = app,
                        setId = destination.arguments!!.getLong("id"),
                        onBack = { nav.popBackStack() },
                        initialAssetId = destination.arguments?.getString("assetId")?.toLongOrNull(),
                        onEditPhoto = { sId, aId -> nav.navigate(LibraryRoutes.edit(sId, aId)) },
                    )
                }
                composable(
                    LibraryRoutes.EDIT,
                    arguments = listOf(
                        navArgument("setId") { type = NavType.LongType },
                        navArgument("assetId") { type = NavType.LongType },
                    ),
                ) { destination ->
                    PhotoEditorScreen(
                        graph = app,
                        setId = destination.arguments!!.getLong("setId"),
                        assetId = destination.arguments!!.getLong("assetId"),
                        onBack = { nav.popBackStack() },
                        onSaved = { nav.popBackStack() },
                    )
                }
                composable(
                    LibraryRoutes.MOMENT,
                    arguments = listOf(navArgument("key") { type = NavType.StringType }),
                ) { destination ->
                    MomentDetailScreen(
                        graph = app,
                        momentKey = Uri.decode(destination.arguments?.getString("key").orEmpty()),
                        onBack = { nav.popBackStack() },
                        onOpenPhoto = { setId, assetId -> nav.navigate(LibraryRoutes.set(setId, assetId)) },
                    )
                }
            }
        }
        if (showBar && activeTab != null) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                LibraryBottomBar(
                    items = libraryTabs,
                    activeRoute = activeTab.route,
                    onTabSelected = ::selectTab,
                    onShoot = onBackToCamera,
                    navInset = navInset,
                )
            }
        }
    }
}
