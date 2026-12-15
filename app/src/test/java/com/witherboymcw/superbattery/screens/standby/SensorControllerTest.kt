package com.witherboymcw.superbattery.screens.standby

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class SensorControllerTest {
    @Test
    fun repeatedStartAndStopRegisterAvailableSensorsOncePerSession() {
        val context = mock<Context>()
        val manager = mock<SensorManager>()
        val light = mock<Sensor>()
        val motion = mock<Sensor>()
        whenever(context.getSystemService(Context.SENSOR_SERVICE)).thenReturn(manager)
        whenever(manager.getDefaultSensor(Sensor.TYPE_LIGHT)).thenReturn(light)
        whenever(manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)).thenReturn(motion)
        val sensors = SensorController {}

        repeat(2) {
            sensors.start(context)
            sensors.start(context)
            sensors.stop()
            sensors.stop()
        }

        verify(manager, times(2)).registerListener(sensors, light, SensorManager.SENSOR_DELAY_UI)
        verify(manager, times(2)).registerListener(sensors, motion, SensorManager.SENSOR_DELAY_UI)
        verify(manager, times(2)).unregisterListener(sensors)
    }
}
