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

/** 驱动拍照后画面“吸入”相册图标的 Genie 变形动画，以及落入后图标的弹性回弹动画。 */
@Stable
class GenieState {
    internal var bitmap by mutableStateOf<Bitmap?>(null)
    internal var from by mutableStateOf<GenieBox?>(null)

    /** 目标视图（相册图标）在根坐标系下的边界（像素）。 */
    var target by mutableStateOf<GenieBox?>(null)

    internal val progress = Animatable(0f)
    private val bounceScale = Animatable(1f)

    /** 应用于目标视图的缩放比例；Genie 动画落地瞬间会短暂大于 1。 */
    val targetScale: Float get() = bounceScale.value

    /** 从 [from] 播放飞向 [target] 的 Genie 动画；若已有动画在运行则直接替换。 */
    suspend fun play(image: Bitmap, from: GenieBox) {
        if (target == null) return bounce()
        bitmap = image
        this.from = from
        progress.snapTo(0f)
        progress.animateTo(1f, tween(620, easing = LinearEasing))
        bitmap = null
        bounce()
    }

    /** 仅播放目标图标的弹跳效果（当无法获取预览帧位图时使用）。 */
    suspend fun bounce() {
        bounceScale.snapTo(1f)
        bounceScale.animateTo(1.22f, tween(130))
        bounceScale.animateTo(1f, spring(dampingRatio = 0.4f))
    }
}

/** 创建并记住 [GenieState] 实例。 */
@Composable
fun rememberGenieState(): GenieState = remember { GenieState() }

/**
 * 全屏叠加绘制层：当 [GenieState.bitmap] 处于动画中时，通过原生 `drawBitmapMesh` 渲染变形网格。
 */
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
