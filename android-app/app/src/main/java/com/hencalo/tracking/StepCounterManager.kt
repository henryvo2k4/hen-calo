package com.hencalo.tracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Ultra-low-power hardware step counter using Android's Sensor.TYPE_STEP_COUNTER.
 * Does NOT use GPS and automatically skips registration if the sensor or permission is unavailable.
 */
class StepCounterManager(
    private val context: Context,
    private val onRawCounterChanged: (Long) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val stepSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var isRegistered = false
    private var lastDispatchedCounter = -1L
    private var lastDispatchedMs = 0L

    val isSensorAvailable: Boolean
        get() = stepSensor != null

    fun hasActivityPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun start() {
        if (isRegistered || stepSensor == null || !hasActivityPermission()) return
        runCatching {
            sensorManager.registerListener(
                this,
                stepSensor,
                SensorManager.SENSOR_DELAY_NORMAL,
            )
            isRegistered = true
        }
    }

    fun stop() {
        if (!isRegistered) return
        runCatching { sensorManager.unregisterListener(this) }
        isRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_STEP_COUNTER) return
        val rawCounter = event.values.firstOrNull()?.toLong() ?: return
        val now = System.currentTimeMillis()
        // Throttle DB writes: update immediately on first read, or every >= 5 steps / >= 4 seconds
        if (lastDispatchedCounter < 0L ||
            (rawCounter - lastDispatchedCounter) >= 5L ||
            (now - lastDispatchedMs) >= 4_000L
        ) {
            lastDispatchedCounter = rawCounter
            lastDispatchedMs = now
            onRawCounterChanged(rawCounter)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
