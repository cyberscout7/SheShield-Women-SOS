package com.sheshield.sos.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.sheshield.sos.core.ShakeCounter

/**
 * Thin Android wrapper around [ShakeCounter]. SYLLABUS: lambdas / higher-order
 * functions - the caller passes `onShake` as a callback.
 */
class ShakeDetector(
    context: Context,
    sensitivity: Float,
    private val onShake: () -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val counter = ShakeCounter(threshold = sensitivity)

    val isSupported: Boolean get() = accelerometer != null

    fun start(): Boolean = accelerometer?.let {
        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
    } ?: false

    fun stop() = sensorManager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        if (counter.onReading(x, y, z, System.currentTimeMillis())) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
