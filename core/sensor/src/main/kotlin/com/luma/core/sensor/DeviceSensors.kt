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
 * How the device is physically held while the UI stays locked to portrait: 0, 90, 180 or 270
 * degrees clockwise from natural portrait (accelerometer-based, like the system camera).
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
 * Rotation (degrees, for graphicsLayer.rotationZ) that keeps text and icons upright for the user;
 * animates along the shortest path when the phone is turned.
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

/** Ambient light in lux, or null when the device has no light sensor or no reading yet. */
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
