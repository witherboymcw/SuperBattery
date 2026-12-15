package com.witherboymcw.superbattery.screens.standby

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt

internal class SensorController(
    private val onTriggerChanged: (Boolean) -> Unit,
) : SensorEventListener {
    private var sensorManager: SensorManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isProximityNear: Boolean = false
    private var isLightDropActive: Boolean = false
    private var isMicroMovementActive: Boolean = false

    private val luxHistory = ArrayDeque<Pair<Long, Float>>()
    private val resetLightDropRunnable = Runnable {
        isLightDropActive = false
        updateCombinedSensorState()
    }

    private var lastAccelMagnitude: Float = -1f
    private val resetMicroMovementRunnable = Runnable {
        isMicroMovementActive = false
        updateCombinedSensorState()
    }

    fun start(context: Context) {
        if (sensorManager != null) return
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        sensorManager = manager
        for (type in intArrayOf(Sensor.TYPE_PROXIMITY, Sensor.TYPE_LIGHT, Sensor.TYPE_ACCELEROMETER)) {
            manager.getDefaultSensor(type)?.let {
                manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || sensorManager == null || event.values.isEmpty()) return
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> handleProximityEvent(event)
            Sensor.TYPE_LIGHT -> handleLightEvent(event)
            Sensor.TYPE_ACCELEROMETER -> if (event.values.size >= 3) handleAccelerometerEvent(event)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun stop() {
        sensorManager?.unregisterListener(this)
        sensorManager = null
        handler.removeCallbacksAndMessages(null)
        luxHistory.clear()
        isProximityNear = false
        isLightDropActive = false
        isMicroMovementActive = false
        lastAccelMagnitude = -1f
    }

    private fun handleProximityEvent(event: SensorEvent) {
        val distance = event.values[0]
        val maxRange = event.sensor.maximumRange
        val isNear = distance < maxRange
        if (isProximityNear != isNear) {
            isProximityNear = isNear
            updateCombinedSensorState()
        }
    }

    private fun handleLightEvent(event: SensorEvent) {
        val currentLux = event.values[0]
        val now = SystemClock.elapsedRealtime()

        while (luxHistory.isNotEmpty() && (now - luxHistory.first().first > 1000L)) {
            luxHistory.removeFirst()
        }

        if (luxHistory.isNotEmpty()) {
            val avgLux = luxHistory.sumOf { (_, lux) -> lux.toDouble() }.toFloat() / luxHistory.size
            val timeSpan = now - luxHistory.first().first
            if (timeSpan >= 200L && avgLux >= 5.0f) {
                val dropRatio = (avgLux - currentLux) / avgLux
                if (dropRatio >= 0.30f) {
                    triggerLightDrop()
                }
            }
        }

        luxHistory.addLast(Pair(now, currentLux))
    }

    private fun triggerLightDrop() {
        isLightDropActive = true
        handler.removeCallbacks(resetLightDropRunnable)
        handler.postDelayed(resetLightDropRunnable, 1500L)
        updateCombinedSensorState()
    }

    private fun handleAccelerometerEvent(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val magnitude = sqrt((x * x + y * y + z * z).toDouble()).toFloat()

        if (lastAccelMagnitude >= 0f) {
            val delta = abs(magnitude - lastAccelMagnitude)
            if (delta > 0.35f) {
                triggerMicroMovement()
            }
        }
        lastAccelMagnitude = magnitude
    }

    private fun triggerMicroMovement() {
        isMicroMovementActive = true
        handler.removeCallbacks(resetMicroMovementRunnable)
        handler.postDelayed(resetMicroMovementRunnable, 2000L)
        updateCombinedSensorState()
    }

    private fun updateCombinedSensorState() {
        onTriggerChanged(isProximityNear || isLightDropActive || isMicroMovementActive)
    }
}
