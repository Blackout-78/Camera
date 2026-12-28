package com.blackout.camera.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackout.camera.data.Aim
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The phone's sense of "up", smoothed. Listens only while the camera screen is open and in front. */
@Composable
fun rememberGravity(active: Boolean): State<FloatArray> {
    val context = LocalContext.current
    val gravity = remember { mutableStateOf(floatArrayOf(0f, 9.81f, 0f)) }
    DisposableEffect(active) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val old = gravity.value
                gravity.value = FloatArray(3) { old[it] * 0.8f + e.values[it] * 0.2f }
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        if (active && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    return gravity
}

/**
 * The open cross. Shows when you are off level, turns green and fades when level, and also fades after a few
 * seconds of holding still (aiming up or down on purpose). Drawn on the screen only, never into photos.
 */
@Composable
fun LevelSight(gravity: State<FloatArray>) {
    val (gx, gy, gz) = gravity.value
    val roll = Aim.roll(gx, gy)
    val pitch = Aim.pitch(gx, gy, gz)
    val level = Aim.isLevel(roll, pitch)
    var shown by remember { mutableStateOf(true) }
    // A new key every time the tilt moves by a few degrees, so the sight comes back and its timer restarts.
    var rest by remember { mutableStateOf(0f to 0f) }
    if (abs(roll - rest.first) > 3f || abs(pitch - rest.second) > 3f) rest = roll to pitch
    LaunchedEffect(level, rest) {
        shown = true
        delay(if (level) 1000L else 4000L)
        shown = false
    }
    val flat = abs(pitch) > 60f // pointing at the floor or sky: left/right level means nothing there
    val alpha by animateFloatAsState(if (shown && !flat) 1f else 0f, tween(300), label = "sight")
    if (alpha == 0f) return
    val color = if (level) Color(0xFF4CD964) else Color.White.copy(alpha = 0.8f)
    Box(Modifier.fillMaxSize().alpha(alpha), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 12.dp.toPx(); val long = 52.dp.toPx(); val short = 42.dp.toPx(); val w = 1.5.dp.toPx()
            val c = center
            rotate(roll, c) {
                for (d in listOf(-1f, 1f)) {
                    drawLine(color, Offset(c.x + d * gap, c.y), Offset(c.x + d * long, c.y), w)
                    drawLine(color, Offset(c.x, c.y + d * gap), Offset(c.x, c.y + d * short), w)
                }
            }
        }
        Text("${abs(roll).roundToInt()}°", color = color, fontSize = 13.sp, modifier = Modifier.offset(x = 66.dp, y = (-10).dp))
        Text("${abs(pitch).roundToInt()}°", color = color, fontSize = 13.sp, modifier = Modifier.offset(x = 14.dp, y = (-50).dp))
    }
}
