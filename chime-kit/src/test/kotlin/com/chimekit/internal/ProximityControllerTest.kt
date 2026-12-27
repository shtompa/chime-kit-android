package com.chimekit.internal

import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class ProximityControllerTest {

    @Test
    fun start_noSensorAvailable_isNoOpAndDoesNotCrash() {
        val sensorManager = mockk<SensorManager>()
        every { sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY) } returns null

        val updates = mutableListOf<Boolean>()
        val controller = ProximityController(sensorManager, powerManager = null) {
            updates.add(it)
        }

        controller.start()
        controller.stop()

        verify(exactly = 0) {
            sensorManager.registerListener(any<SensorEventListener>(), any<Sensor>(), any<Int>())
        }
        assertEquals(listOf(false), updates)
    }

    @Test
    fun stop_calledTwice_unregistersListenerOnlyOnce() {
        val sensor = mockk<Sensor>(relaxed = true)
        val sensorManager = mockk<SensorManager>(relaxed = true)
        val wakeLock = mockk<PowerManager.WakeLock>(relaxed = true)
        val powerManager = mockk<PowerManager>(relaxed = true)

        every { sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY) } returns sensor
        every {
            powerManager.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, any())
        } returns wakeLock

        val controller = ProximityController(sensorManager, powerManager) {}
        controller.start()
        controller.stop()
        controller.stop()

        verify(exactly = 1) { sensorManager.unregisterListener(any<SensorEventListener>()) }
    }
}
