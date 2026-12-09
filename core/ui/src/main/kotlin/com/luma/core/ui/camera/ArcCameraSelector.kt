package com.luma.core.ui.camera

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaDims
import com.luma.core.designsystem.LumaShapes
import com.luma.core.model.camera.CameraProfile
import androidx.compose.ui.res.painterResource
import com.luma.core.ui.localizedName
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.withTimeoutOrNull

private const val STEP_DEG = 15f
private const val RADIUS_DP = 300f
private const val DROP = 0.95f
private const val DRAG_DP_PER_ITEM = 80f
private const val LONG_PRESS_MS = 450L
private const val DOUBLE_TAP_MS = 250L
private const val MIN_OFFSET = -0.35f
private const val MAX_OFFSET_MARGIN = 0.65f

/** 选择器区域顶部到弧形中心线（即激活快门圆盘中心）的垂直距离。 */
val ArcCenterY: Dp = LumaDims.ArcActiveOuter / 2

private enum class Outcome { Up, Drag, Cancel }

/**
 * 原型弧形相机转盘（`#arc`）：各相机项分布在半径 300dp、步进 15° 的圆弧上，居中的项会放大并融入快门环。
 * 拖动会更新浮点偏移量，松手后吸附回最近一项；点击两侧项可将其居中。
 * 在居中快门上：单击拍照、双击切换前后摄、长按开始录像。
 * 调用方需确保该区域顶部位于弧线中心上方 [ArcCenterY] 处。
 */
@Composable
fun ArcCameraSelector(
    cameras: List<CameraProfile>,
    selectedIndex: Int,
    recording: Boolean,
    onSelect: (Int) -> Unit,
    onFocusChange: (index: Int, dragging: Boolean) -> Unit,
    onShutterTap: () -> Unit,
    onShutterDoubleTap: () -> Unit,
    onShutterLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    iconRotation: Float = 0f,
) {
    var pos by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentRecording by rememberUpdatedState(recording)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnFocus by rememberUpdatedState(onFocusChange)
    val currentTap by rememberUpdatedState(onShutterTap)
    val currentDoubleTap by rememberUpdatedState(onShutterDoubleTap)
    val currentLong by rememberUpdatedState(onShutterLongPress)
    val slotCount = cameras.size
    val touchSlop = LocalViewConfiguration.current.touchSlop

    // 非拖动状态下，将浮点位置平滑动画至当前选中的整数索引
    LaunchedEffect(selectedIndex, dragging) {
        if (!dragging) {
            animate(pos, selectedIndex.toFloat(), animationSpec = tween(450, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))) { v, _ -> pos = v }
        }
    }

    BoxWithConstraints(
        modifier.pointerInput(slotCount) {
            val radius = RADIUS_DP.dp.toPx()
            val dragPx = DRAG_DP_PER_ITEM.dp.toPx()
            val centerY = ArcCenterY.toPx()
            val maxOffset = slotCount - MAX_OFFSET_MARGIN

            // 根据圆弧几何位置命中测试，返回触点所在的相机索引
            fun hitIndex(p: Offset): Int? {
                var best: Int? = null
                var bestDist = Float.MAX_VALUE
                for (i in 0 until slotCount) {
                    val d = i - pos
                    if (abs(d) > 4f) continue
                    val a = Math.toRadians((d * STEP_DEG).toDouble())
                    val cx = size.width / 2f + (sin(a) * radius).toFloat()
                    val cy = centerY + ((1 - cos(a)) * radius * DROP).toFloat()
                    val scale = 1f - min(abs(d), 3f) * 0.13f
                    val r = (if (abs(d) < 0.5f) LumaDims.ArcActiveOuter else LumaDims.ArcItem).toPx() / 2f * scale
                    val dist = hypot(p.x - cx, p.y - cy)
                    if (dist <= r && dist < bestDist) {
                        best = i
                        bestDist = dist
                    }
                }
                return best
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val hit = hitIndex(down.position)
                val onShutter = hit != null && hit == currentSelected
                val startPos = pos
                val canLongPress = onShutter && !currentRecording

                val outcome = withTimeoutOrNull(if (canLongPress) LONG_PRESS_MS else Long.MAX_VALUE) {
                    var result: Outcome? = null
                    while (result == null) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        result = when {
                            change == null -> Outcome.Cancel
                            !change.pressed -> Outcome.Up
                            abs(change.position.x - down.position.x) > touchSlop -> Outcome.Drag
                            else -> null
                        }
                    }
                    result
                }

                when (outcome) {
                    // 在快门上按住超时未抬起：触发长按录像
                    null -> {
                        currentLong()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                    }
                    Outcome.Up -> when {
                        !onShutter -> hit?.let { currentOnSelect(it) }
                        // 停止录像时需立即响应，不等待双击判定窗口
                        currentRecording -> currentTap()
                        else -> {
                            val second = withTimeoutOrNull(DOUBLE_TAP_MS) { awaitFirstDown(requireUnconsumed = false) }
                            if (second != null && hitIndex(second.position) == currentSelected) {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == second.id }
                                    if (change == null || !change.pressed) break
                                }
                                currentDoubleTap()
                            } else {
                                currentTap()
                            }
                        }
                    }
                    Outcome.Drag -> {
                        dragging = true
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            val dx = change.position.x - down.position.x
                            pos = (startPos - dx / dragPx).coerceIn(MIN_OFFSET, maxOffset)
                            currentOnFocus(pos.roundToInt().coerceIn(0, slotCount - 1), true)
                        }
                        val target = pos.roundToInt().coerceIn(0, (slotCount - 1).coerceAtLeast(0))
                        dragging = false
                        currentOnSelect(target)
                        currentOnFocus(target, false)
                    }
                    Outcome.Cancel -> Unit
                }
            }
        },
    ) {
        val radiusPx = with(LocalDensity.current) { RADIUS_DP.dp.toPx() }
        val originX = maxWidth / 2 - LumaDims.ArcActiveOuter / 2
        for (i in 0 until slotCount) {
            val d = i - pos
            if (abs(d) > 4.5f) continue
            val cam = cameras.getOrNull(i) ?: continue
            key(cam.id) {
                ArcItem(
                    camera = cam,
                    d = d,
                    radiusPx = radiusPx,
                    recording = recording,
                    iconRotation = iconRotation,
                    modifier = Modifier.offset(originX, ArcCenterY - LumaDims.ArcActiveOuter / 2),
                )
            }
        }
    }
}

/** 绘制转盘上的单个相机圆盘项，依据距中心偏移 [d] 计算弧线位移、缩放与透明度。 */
@Composable
private fun ArcItem(camera: CameraProfile, d: Float, radiusPx: Float, recording: Boolean, iconRotation: Float, modifier: Modifier) {
    val ad = min(abs(d), 3f)
    val active = abs(d) < 0.5f
    val t by animateFloatAsState(if (active) 1f else 0f, tween(300), label = "arcActive")
    val a = Math.toRadians((d * STEP_DEG).toDouble())
    val outer = lerp(LumaDims.ArcItem, LumaDims.ArcActiveOuter, t)
    val label = camera.localizedName()

    Box(
        modifier
            .size(LumaDims.ArcActiveOuter)
            .zIndex(10f - (ad * 3).roundToInt())
            .graphicsLayer {
                translationX = (sin(a) * radiusPx).toFloat()
                translationY = ((1 - cos(a)) * radiusPx * DROP).toFloat()
                rotationZ = d * STEP_DEG
                val s = 1f - ad * 0.13f
                scaleX = s
                scaleY = s
                this.alpha = 1f - ad * 0.28f
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(outer)
                .shadow(8.dp, LumaShapes.Circle, clip = false, ambientColor = Color.Black.copy(alpha = 0.42f), spotColor = Color.Black.copy(alpha = 0.42f))
                .clip(LumaShapes.Circle)
                .background(lerp(LumaColors.CamItemBg, LumaColors.ActiveRingGlass, t))
                .border(1.dp, lerp(LumaColors.CamBorder, Color.White.copy(alpha = 0.54f), t), LumaShapes.Circle),
            contentAlignment = Alignment.Center,
        ) {
            // 相机激活时封面本身保持不变，仅缩进快门环内部；
            // 反向抵消弧线倾角并叠加设备旋转角，使图标与封面在用户视角下保持正向。
            CameraCover(
                camera,
                Modifier.size(lerp(LumaDims.ArcItem, LumaDims.ArcActiveCore, t))
                    .clip(LumaShapes.Circle)
                    .graphicsLayer { rotationZ = iconRotation - d * STEP_DEG },
                glyphBadge = false,
            )
        }
        if (t > 0.01f) ShutterFace(recording = recording, modifier = Modifier.size(LumaDims.ArcActiveOuter).alpha(t))
    }
}

/** 绘制激活（居中）相机外围的快门环边框与录像呼吸红点。 */
@Composable
private fun ShutterFace(recording: Boolean, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "recPulse")
        .animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "recPulseAlpha")
    Box(modifier) {
        Canvas(Modifier.size(LumaDims.ArcActiveOuter)) {
            val c = center
            val coreR = LumaDims.ArcActiveCore.toPx() / 2
            val ringOuterR = LumaDims.ArcActiveRing.toPx() / 2
            val ringW = 5.dp.toPx()
            // 柔和的内阴影使中心封面像镜头镜片一样与外环产生层次感
            drawCircle(
                Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f)), center = c, radius = coreR),
                coreR, c,
            )
            drawCircle(Color.Black.copy(alpha = 0.58f), ringOuterR + 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            val ringColor = if (recording) LumaColors.RecordRed.copy(alpha = pulse) else Color(0xEBEFF2F6)
            drawCircle(ringColor, ringOuterR - ringW / 2, c, style = Stroke(ringW))
        }
        if (recording) {
            Box(
                Modifier
                    .offset(76.dp, 14.dp)
                    .size(7.dp)
                    .shadow(7.dp, LumaShapes.Circle, clip = false, ambientColor = LumaColors.RecordGlowRed, spotColor = LumaColors.RecordGlowRed)
                    .background(LumaColors.RecordGlowRed, LumaShapes.Circle),
            )
        }
    }
}
