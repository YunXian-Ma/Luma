package com.luma.feature.gallery.set

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luma.core.designsystem.FramedPhoto
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import java.io.File
import java.util.Locale
import com.luma.core.ui.R as UiR

/** Full-screen swipe through the tiles of a grid, starting at [start]; each tile pinches to zoom. */
@Composable
internal fun GridTileViewer(tiles: List<File>, start: Int, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val tilesState = rememberUpdatedState(tiles)
        val pager = rememberPagerState(initialPage = start.coerceIn(0, (tiles.size - 1).coerceAtLeast(0)), pageCount = { tilesState.value.size })
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                tilesState.value.getOrNull(page)?.let { FramedPhoto(it, Modifier.fillMaxSize(), frameless = true) }
            }
            LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), onClose, Modifier.statusBarsPadding().padding(16.dp))
            Text(
                String.format(Locale.US, "%d / %d", pager.currentPage + 1, tiles.size),
                color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 26.dp),
            )
        }
    }
}

/**
 * Immersive single-photo viewer: black backdrop, the photo at full size with pinch / double-tap zoom.
 * A single tap or the close button goes back.
 */
@Composable
internal fun PhotoViewer(photo: File, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            FramedPhoto(photo, Modifier.fillMaxSize(), frameless = true, onTap = onClose)
            LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), onClose, Modifier.statusBarsPadding().padding(16.dp))
        }
    }
}
