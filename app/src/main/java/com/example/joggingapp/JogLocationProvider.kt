package com.example.joggingapp

import android.content.Context
import android.location.Location
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import org.osmdroid.views.overlay.mylocation.IMyLocationConsumer
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider

/**
 * Feeds the map's "you are here" dot. Unlike osmdroid's GpsMyLocationProvider it does not keep
 * location on: the overlay stays enabled so the dot remains drawn, while GPS is read only for
 * [once] or between setLive(true) and setLive(false).
 */
class JogLocationProvider(context: Context) : IMyLocationProvider {
    private val client = LocationServices.getFusedLocationProviderClient(context)
    private var consumer: IMyLocationConsumer? = null
    private var last: Location? = null
    private var live = false
    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) { result.lastLocation?.let(::push) }
    }

    /** SystemClock.elapsedRealtime() of the newest fix, 0 before the first. */
    var lastFixAt = 0L
        private set

    private fun push(location: Location) {
        // No bearing: the overlay would rotate the picture pin to match it.
        val fix = Location(location.provider).apply {
            latitude = location.latitude
            longitude = location.longitude
            accuracy = location.accuracy
            time = location.time
        }
        last = fix
        lastFixAt = SystemClock.elapsedRealtime()
        consumer?.onLocationChanged(fix, this)
    }

    /** One fix, then location is off again. Does nothing without permission. */
    fun once() {
        val request = CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_HIGH_ACCURACY).build()
        try {
            client.getCurrentLocation(request, null).addOnSuccessListener { it?.let(::push) }
        } catch (_: SecurityException) {}
    }

    /** Drop the remembered fix, so the map can't keep showing it once location is off. */
    fun forget() {
        last = null
        lastFixAt = 0L
    }

    fun setLive(on: Boolean) {
        if (on == live) return
        if (!on) {
            client.removeLocationUpdates(callback)
            live = false
            return
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L).build()
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            live = true
        } catch (_: SecurityException) {}
    }

    override fun startLocationProvider(myLocationConsumer: IMyLocationConsumer?): Boolean {
        consumer = myLocationConsumer
        return true
    }

    override fun stopLocationProvider() { setLive(false); consumer = null }
    override fun getLastKnownLocation(): Location? = last
    override fun destroy() = stopLocationProvider()
}
