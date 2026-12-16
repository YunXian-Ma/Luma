package com.luma.core.sensor

/** 根据原始方向角计算水平仪所需的微调角度；方向无效（如平放）时返回 null。 */
internal fun levelCorrection(orientation: Int): Float? =
    if (orientation in 0..359) (45 - (orientation + 45) % 90).toFloat() else null

/**
 * 将 `OrientationEventListener` 的原始角度（0..359，从自然竖屏顺时针计算；平放或未知时为 -1）
 * 吸附到 0/90/180/270 四个标准角度。只有当设备进入另一象限的 [SNAP_WINDOW] 容差范围内
 * （即倾斜超过约 60 度）时才切换方向，从而避免边界处频繁抖动。
 */
fun snapRotation(rawDegrees: Int, current: Int): Int {
    if (rawDegrees < 0) return current
    val raw = rawDegrees % 360
    val nearest = ((raw + 45) / 90 % 4) * 90
    if (nearest == current) return current
    return if (angularDistance(raw, nearest) <= SNAP_WINDOW) nearest else current
}

/** 计算从当前浮点角度 [from] 动画旋转到吸附目标角度 [to] 的最短路径目标值（单位：度）。 */
fun shortestRotationTarget(from: Float, to: Int): Float {
    var delta = (to - from) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return from + delta
}

/** 计算两个角度（0..359）在圆周上的最小夹角。 */
private fun angularDistance(a: Int, b: Int): Int {
    val d = Math.floorMod(a - b, 360)
    return minOf(d, 360 - d)
}

/** 方向吸附窗口半径（度）；距目标象限中心 30° 内才触发切换（即约 60° 滞回）。 */
private const val SNAP_WINDOW = 30
