package com.example.joggingapp

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.SystemClock

/**
 * The height to store with each accepted GPS fix: from the barometer, or from GPS when there is
 * no barometer or it has sent nothing (Android's "Sensors off" tile). The first height picks the
 * source for the whole activity, so the two are never mixed.
 */
class AltitudeSource(context: Context) : SensorEventListener {

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val barometer: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private var pressureHpa = 0f
    private var readAtMs = 0L

    val hasBarometer: Boolean get() = barometer != null

    /** Where this activity's heights come from; null until the first one. */
    var fromBarometer: Boolean? = null
        private set

    fun start() {
        pressureHpa = 0f
        readAtMs = 0L
        fromBarometer = null
        barometer?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val now = SystemClock.elapsedRealtime()
        val raw = e.values[0]
        // Light low-pass filter against gusts; start afresh after a gap.
        pressureHpa = if (pressureHpa <= 0f || now - readAtMs > STALE_MS) raw
                      else pressureHpa + 0.2f * (raw - pressureHpa)
        readAtMs = now
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /** Metres, or null when there is no trustworthy reading for this fix. */
    fun altitudeFor(location: Location): Double? {
        if (fromBarometer != false && pressureHpa > 0f) {
            if (SystemClock.elapsedRealtime() - readAtMs > STALE_MS) return null
            fromBarometer = true
            return SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressureHpa).toDouble()
        }
        if (!location.hasAltitude()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasVerticalAccuracy() &&
            location.verticalAccuracyMeters > MAX_VERTICAL_ACCURACY_M) return null
        fromBarometer = false
        return location.altitude
    }

    private companion object {
        const val STALE_MS = 10_000L
        const val MAX_VERTICAL_ACCURACY_M = 20f
    }
}
