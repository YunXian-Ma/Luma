package com.luma.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/** Drives the capture "genie" into the gallery icon and the icon's bounce afterwards. */
@Stable
class GenieState {
    internal var bitmap by mutableStateOf<Bitmap?>(null)
    internal var from by mutableStateOf<GenieBox?>(null)

    /** Bounds (root coordinates, px) of the view the picture flies into. */
    var target by mutableStateOf<GenieBox?>(null)

    internal val progress = Animatable(0f)
    private val bounceScale = Animatable(1f)

    /** Scale to apply to the target view; > 1 briefly after a genie lands. */
    val targetScale: Float get() = bounceScale.value

    /** Plays the genie from [from] into [target]; a newer call replaces a running one. */
    suspend fun play(image: Bitmap, from: GenieBox) {
        if (target == null) return bounce()
        bitmap = image
        this.from = from
        progress.snapTo(0f)
        progress.animateTo(1f, tween(620, easing = LinearEasing))
        bitmap = null
        bounce()
    }

    /** Icon pop without the flight (used when no preview frame is available). */
    suspend fun bounce() {
        bounceScale.snapTo(1f)
        bounceScale.animateTo(1.22f, tween(130))
        bounceScale.animateTo(1f, spring(dampingRatio = 0.4f))
    }
}

@Composable
fun rememberGenieState(): GenieState = remember { GenieState() }

@Composable
fun GenieOverlay(state: GenieState, modifier: Modifier = Modifier) {
    val bmp = state.bitmap ?: return
    val from = state.from ?: return
    val to = state.target ?: return
    val t = state.progress.value
    Canvas(modifier.fillMaxSize()) {
        val verts = GenieMath.mesh(t, from, to)
        drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bmp, GenieMath.COLS, GenieMath.ROWS, verts, 0, null, 0, null) }
    }
}
