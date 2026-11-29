package com.luma.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.model.album.AlbumRef
import com.luma.feature.gallery.GalleryScreen
import com.luma.feature.gallery.MomentDetailScreen
import com.luma.feature.gallery.MomentsScreen
import com.luma.feature.gallery.PhotosScreen
import com.luma.feature.gallery.album.AlbumScreen
import com.luma.feature.gallery.set.PhotoSetScreen
import com.luma.feature.settings.ProfileScreen

private object LibraryRoutes {
    const val GALLERY = "gallery"
    const val PHOTOS = "photos"
    const val MOMENTS = "moments"
    const val PROFILE = "profile"
    const val ALBUM = "album/{ref}"
    const val SET = "set/{id}?assetId={assetId}"
    const val MOMENT = "moment/{key}"

    val roots = setOf(GALLERY, PHOTOS, MOMENTS, PROFILE)

    fun album(ref: AlbumRef) = "album/${ref.routeArg()}"
    fun set(id: Long, assetId: Long? = null) =
        if (assetId == null) "set/$id" else "set/$id?assetId=$assetId"

    fun moment(key: String) = "moment/${Uri.encode(key)}"
}

private enum class LibraryTab(val route: String, val label: Int, val icon: LumaIcon) {
    PHOTOS(LibraryRoutes.PHOTOS, R.string.tab_photo, LumaIcon.Photo),
    GALLERY(LibraryRoutes.GALLERY, R.string.tab_gallery, LumaIcon.Gallery),
    MOMENTS(LibraryRoutes.MOMENTS, R.string.tab_moments, LumaIcon.Moments),
    PROFILE(LibraryRoutes.PROFILE, R.string.tab_profile, LumaIcon.Person),
}

@Composable
fun LibraryNavHost(
    app: LumaApplication,
    onBackToCamera: () -> Unit,
    onCreateCamera: () -> Unit,
    onChrome: (lightStatusBar: Boolean, lightNavigationBar: Boolean) -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val currentRoute = entry?.destination?.route
    val activeTab = LibraryTab.entries.firstOrNull { it.route == currentRoute }
    val atLibraryRoot = currentRoute != null && currentRoute in LibraryRoutes.roots
    BackHandler(enabled = atLibraryRoot, onBack = onBackToCamera)
    SideEffect { onChrome(atLibraryRoot, atLibraryRoot) }

    // Read the live destination: the bar keeps this handler across recompositions, so captured tab state goes stale.
    fun selectTab(next: LibraryTab) {
        val current = nav.currentDestination?.route
        if (next.route != current) {
            nav.navigate(next.route) {
                popUpTo(LibraryRoutes.GALLERY) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (atLibraryRoot && activeTab != null) {
                LibraryBottomBar(activeTab, ::selectTab)
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = LibraryRoutes.GALLERY,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            composable(LibraryRoutes.GALLERY) {
                GalleryScreen(
                    graph = app,
                    onBack = onBackToCamera,
                    onOpenAlbum = { nav.navigate(LibraryRoutes.album(it)) },
                )
            }
            composable(LibraryRoutes.PHOTOS) {
                PhotosScreen(
                    graph = app,
                    onBack = onBackToCamera,
                    onOpenPhoto = { setId, assetId -> nav.navigate(LibraryRoutes.set(setId, assetId)) },
                )
            }
            composable(LibraryRoutes.MOMENTS) {
                MomentsScreen(
                    graph = app,
                    onBack = onBackToCamera,
                    onOpenMoment = { nav.navigate(LibraryRoutes.moment(it)) },
                )
            }
            composable(LibraryRoutes.PROFILE) {
                ProfileScreen(onBack = onBackToCamera)
            }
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
                    onCreateCamera = onCreateCamera,
                    initialAssetId = destination.arguments?.getString("assetId")?.toLongOrNull(),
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
}

@Composable
private fun LibraryBottomBar(active: LibraryTab, onTabSelected: (LibraryTab) -> Unit) {
    val palette = LocalLumaPalette.current
    val colors = NavigationBarItemDefaults.colors(
        selectedIconColor = palette.accent,
        selectedTextColor = palette.ink,
        indicatorColor = palette.accent.copy(alpha = 0.14f),
        unselectedIconColor = palette.mute,
        unselectedTextColor = palette.mute,
    )
    NavigationBar(containerColor = palette.card, tonalElevation = 0.dp) {
        LibraryTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == active,
                onClick = { onTabSelected(tab) },
                icon = { LumaIconGlyph(tab.icon, androidx.compose.material3.LocalContentColor.current, size = 22.dp) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
                colors = colors,
            )
        }
    }
}
