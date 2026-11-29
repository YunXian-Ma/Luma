package com.luma.core.sensor

internal fun levelCorrection(orientation: Int): Float? =
    if (orientation in 0..359) (45 - (orientation + 45) % 90).toFloat() else null

/**
 * Snaps a raw OrientationEventListener angle (0..359, clockwise from natural portrait, or -1 when
 * flat/unknown) to 0/90/180/270. The current value is kept until the device is within
 * [SNAP_WINDOW] degrees of another quadrant, i.e. tilted past ~60 degrees, so it does not flicker.
 */
fun snapRotation(rawDegrees: Int, current: Int): Int {
    if (rawDegrees < 0) return current
    val raw = rawDegrees % 360
    val nearest = ((raw + 45) / 90 % 4) * 90
    if (nearest == current) return current
    return if (angularDistance(raw, nearest) <= SNAP_WINDOW) nearest else current
}

/** Shortest-path target for animating from [from] to the snapped [to] (both in degrees). */
fun shortestRotationTarget(from: Float, to: Int): Float {
    var delta = (to - from) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return from + delta
}

private fun angularDistance(a: Int, b: Int): Int {
    val d = Math.floorMod(a - b, 360)
    return minOf(d, 360 - d)
}

private const val SNAP_WINDOW = 30
