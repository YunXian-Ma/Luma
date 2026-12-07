package com.luma.app.navigation

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.luma.app.R
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaType

internal data class LibraryBarItem(
    val route: String,
    val label: Int,
    val icon: LumaIcon,
)

internal val LIBRARY_BAR_HEIGHT = 58.dp
private val SHOOT_HALO = 66.dp
private val SHOOT_ICON = 58.dp
private const val SHOOT_ABOVE = 0.3f
private const val ICON_PX = 240

/**
 * Solid bar docked to the bottom edge and running under the system navigation area.
 * The shoot button is the app's own icon standing above the bar's top edge.
 */
@Composable
internal fun LibraryBottomBar(
    items: List<LibraryBarItem>,
    activeRoute: String,
    onTabSelected: (LibraryBarItem) -> Unit,
    onShoot: () -> Unit,
    navInset: Dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(20.dp, shape, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.18f))
                .background(palette.card, shape)
                .padding(bottom = navInset)
                .height(LIBRARY_BAR_HEIGHT)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, tab ->
                if (index == 2) Spacer(Modifier.weight(1f))
                BarTab(tab, selected = tab.route == activeRoute, onClick = { onTabSelected(tab) }, modifier = Modifier.weight(1f))
            }
        }
        ShootButton(
            onShoot,
            Modifier.align(Alignment.TopCenter).offset(y = -(SHOOT_HALO * SHOOT_ABOVE)),
        )
    }
}

@Composable
private fun BarTab(tab: LibraryBarItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    val tint by animateColorAsState(if (selected) palette.accent else palette.mute, label = "tabTint")
    Column(
        modifier
            .fillMaxHeight()
            .selectable(selected, role = Role.Tab, onClick = onClick, interactionSource = null, indication = null),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
        ) { LumaIconGlyph(tab.icon, tint, size = 18.dp) }
        Text(stringResource(tab.label), style = LumaType.Tiny.copy(fontSize = 10.sp), color = tint, maxLines = 1)
    }
}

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

private fun Context.appIconBitmap(sizePx: Int): ImageBitmap {
    val drawable = checkNotNull(ContextCompat.getDrawable(this, R.mipmap.ic_launcher))
    return drawable.toBitmap(sizePx, sizePx).asImageBitmap()
}
