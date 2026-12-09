package com.luma.core.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.OrientationEventListener
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * 在 UI 锁定竖屏的同时，监听设备实际的物理握持方向：以自然竖屏为基准顺时针 0、90、180 或 270 度
 * （基于加速度计/方向传感器，与系统相机行为一致）。
 */
@Composable
fun rememberDeviceRotation(): State<Int> {
    val context = LocalContext.current
    val rotation = remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                rotation.intValue = snapRotation(orientation, rotation.intValue)
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
    return rotation
}

/**
 * 计算用于 `graphicsLayer.rotationZ` 的旋转角度（单位：度），使文字和图标在用户视角下始终保持正向；
 * 当手机旋转时沿最短角度路径平滑过渡。
 */
@Composable
fun rememberUprightRotation(): Float {
    val device by rememberDeviceRotation()
    val anim = remember { Animatable(0f) }
    LaunchedEffect(device) {
        anim.animateTo(shortestRotationTarget(anim.value, -device), tween(300))
    }
    return anim.value
}

/**
 * 监听用于相机水平仪的倾斜校正角度（相对最近 90 度象限的偏移，单位：度）；
 * 设备平放或方向未知时返回 null。
 */
@Composable
fun rememberLevelCorrection(): Float? {
    val context = LocalContext.current
    var angle by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                angle = levelCorrection(orientation)
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
    return angle
}

/** 监听环境光传感器照度（单位：lux）；若设备无光线传感器或尚未读到数据则返回 null。 */
@Composable
fun rememberAmbientLux(): Float? {
    val context = LocalContext.current
    var lux by remember { mutableFloatStateOf(Float.NaN) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                lux = event.values.firstOrNull() ?: Float.NaN
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { manager?.unregisterListener(listener) }
    }
    return lux.takeUnless { it.isNaN() }
}
