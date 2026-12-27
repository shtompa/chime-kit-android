package com.chimekit.internal

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Safely manages the device proximity sensor and screen-off wake lock during audio calls.
 *
 * Fixes two bugs from `android-main`:
 * 1. `ProximitySensor` was previously initialized in `Application.onTerminate()` (never called).
 * 2. Force-unwrapped `proximitySensor!!.maximumRange` could crash on devices without a sensor.
 */
internal class ProximityController(
    private val sensorManager: SensorManager?,
    private val powerManager: PowerManager?,
    private val onProximityChanged: (isNear: Boolean) -> Unit
) {
    private val isActive = AtomicBoolean(false)
    private val wakeLockHeld = AtomicBoolean(false)
    private var proximitySensor: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val sensor = proximitySensor ?: return
            val distance = event?.values?.firstOrNull() ?: return
            val isNear = distance < sensor.maximumRange
            onProximityChanged(isNear)
            updateWakeLock(shouldHold = isNear)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Enables proximity monitoring if the device provides a proximity sensor.
     */
    fun start() {
        val manager = sensorManager ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY) ?: return
        if (!isActive.compareAndSet(false, true)) return

        proximitySensor = sensor
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
            WAKE_LOCK_TAG
        )?.apply { setReferenceCounted(false) }

        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    /**
     * Stops proximity monitoring and releases the wake lock idempotently.
     */
    fun stop() {
        if (isActive.compareAndSet(true, false)) {
            runCatching { sensorManager?.unregisterListener(listener) }
        }
        updateWakeLock(shouldHold = false)
        onProximityChanged(false)
        proximitySensor = null
        wakeLock = null
    }

    private fun updateWakeLock(shouldHold: Boolean) {
        val lock = wakeLock ?: return
        if (shouldHold) {
            if (wakeLockHeld.compareAndSet(false, true) && !lock.isHeld) {
                runCatching { lock.acquire(MAX_WAKE_LOCK_TIMEOUT_MS) }
            }
        } else {
            if (wakeLockHeld.compareAndSet(true, false) && lock.isHeld) {
                runCatching { lock.release() }
            }
        }
    }

    companion object {
        private const val WAKE_LOCK_TAG = "chime-kit:proximity"
        private const val MAX_WAKE_LOCK_TIMEOUT_MS = 2 * 60 * 60 * 1000L // 2 hours safety cap

        fun create(
            context: Context,
            onProximityChanged: (isNear: Boolean) -> Unit
        ): ProximityController {
            val appContext = context.applicationContext
            return ProximityController(
                sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager,
                powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager,
                onProximityChanged = onProximityChanged
            )
        }
    }
}
