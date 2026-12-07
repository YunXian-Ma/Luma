package com.luma.app

import android.net.Uri
import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.GlassBackdrop
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LumaType
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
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
import com.luma.feature.camera.CamerasScreen
import com.luma.feature.gallery.GalleryScreen
import com.luma.feature.gallery.MomentDetailScreen
import com.luma.feature.gallery.MomentsScreen
import com.luma.feature.gallery.album.AlbumScreen
import com.luma.feature.gallery.edit.PhotoEditorScreen
import com.luma.feature.gallery.set.PhotoSetScreen
import com.luma.feature.settings.ProfileScreen

private object LibraryRoutes {
    const val GALLERY = "gallery"
    const val CAMERAS = "cameras"
    const val MOMENTS = "moments"
    const val PROFILE = "profile"
    const val ALBUM = "album/{ref}"
    const val SET = "set/{id}?assetId={assetId}"
    const val EDIT = "edit/{setId}/{assetId}"
    const val MOMENT = "moment/{key}"

    val roots = setOf(CAMERAS, GALLERY, MOMENTS, PROFILE)

    fun album(ref: AlbumRef) = "album/${ref.routeArg()}"
    fun set(id: Long, assetId: Long? = null) =
        if (assetId == null) "set/$id" else "set/$id?assetId=$assetId"
    fun edit(setId: Long, assetId: Long) = "edit/$setId/$assetId"

    fun moment(key: String) = "moment/${Uri.encode(key)}"
}

/** The shoot button sits between [GALLERY] and [MOMENTS] in the bar. */
private enum class LibraryTab(val route: String, val label: Int, val icon: LumaIcon) {
    CAMERAS(LibraryRoutes.CAMERAS, R.string.tab_cameras, LumaIcon.Camera),
    GALLERY(LibraryRoutes.GALLERY, R.string.tab_gallery, LumaIcon.Gallery),
    MOMENTS(LibraryRoutes.MOMENTS, R.string.tab_moments, LumaIcon.Moments),
    PROFILE(LibraryRoutes.PROFILE, R.string.tab_profile, LumaIcon.Person),
}

@Composable
fun LibraryNavHost(
    app: LumaApplication,
    onBackToCamera: () -> Unit,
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

    val showBar = atLibraryRoot && activeTab != null
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barInset = if (showBar) navInset + BAR_HEIGHT + 16.dp else 0.dp
    GlassBackdrop {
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
                composable(LibraryRoutes.CAMERAS) {
                    CamerasScreen(graph = app)
                }
                composable(LibraryRoutes.MOMENTS) {
                    MomentsScreen(
                        graph = app,
                        onOpenMoment = { nav.navigate(LibraryRoutes.moment(it)) },
                    )
                }
                composable(LibraryRoutes.PROFILE) {
                    ProfileScreen(graph = app)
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
            LibraryBottomBar(
                active = activeTab,
                onTabSelected = ::selectTab,
                onShoot = onBackToCamera,
                navInset = navInset,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * Solid bar docked to the bottom edge and running under the system navigation area, so scrolling content
 * never shows through it. The shoot button is the app's own icon, standing 30% above the bar's top edge.
 */
@Composable
private fun LibraryBottomBar(
    active: LibraryTab,
    onTabSelected: (LibraryTab) -> Unit,
    onShoot: () -> Unit,
    navInset: Dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .shadow(20.dp, shape, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.18f))
                .background(palette.card, shape)
                .padding(bottom = navInset)
                .height(BAR_HEIGHT)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LibraryTab.entries.forEachIndexed { index, tab ->
                if (index == 2) Spacer(Modifier.weight(1f))
                BarTab(tab, selected = tab == active, onClick = { onTabSelected(tab) }, modifier = Modifier.weight(1f))
            }
        }
        ShootButton(
            onShoot,
            Modifier.align(Alignment.TopCenter).offset(y = -(SHOOT_HALO * SHOOT_ABOVE)),
        )
    }
}

@Composable
private fun BarTab(tab: LibraryTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    val tint by animateColorAsState(if (selected) palette.accent else palette.mute, label = "tabTint")
    Column(
        modifier.fillMaxHeight().selectable(selected, role = Role.Tab, onClick = onClick, interactionSource = null, indication = null),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.clip(CircleShape).background(if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
        ) { LumaIconGlyph(tab.icon, tint, size = 18.dp) }
        Text(stringResource(tab.label), style = LumaType.Tiny.copy(fontSize = 10.sp), color = tint, maxLines = 1)
    }
}

/** The app's own icon on a glass halo: one tap back to the viewfinder. */
@Composable
private fun ShootButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val icon = remember(context) { context.appIconBitmap(ICON_PX) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shootScale",
    )
    Box(
        modifier
            .size(SHOOT_HALO)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(12.dp, CircleShape, clip = false, ambientColor = palette.accent.copy(alpha = 0.45f), spotColor = palette.accent.copy(alpha = 0.45f))
            .background(Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = icon,
            contentDescription = stringResource(R.string.tab_shoot),
            modifier = Modifier
                .size(SHOOT_ICON)
                .clip(CircleShape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        )
    }
}

private const val ICON_PX = 240

private val BAR_HEIGHT = 58.dp
private val SHOOT_HALO = 66.dp
private val SHOOT_ICON = 58.dp

/** Share of the halo that stands above the bar's top edge. */
private const val SHOOT_ABOVE = 0.3f

/** Renders the launcher icon (adaptive on API 26+) so it can be drawn like any image. */
private fun Context.appIconBitmap(sizePx: Int): ImageBitmap {
    val drawable = checkNotNull(ContextCompat.getDrawable(this, R.mipmap.ic_launcher))
    return drawable.toBitmap(sizePx, sizePx).asImageBitmap()
}
