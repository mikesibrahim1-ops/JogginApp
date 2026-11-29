package com.example.joggingapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** A single location fix, and writing it to the web link. Nothing here keeps location on. */
object BuddyPing {

    /** One fresh fix as (lat, lon), or null (no permission, location off, or app not allowed). */
    suspend fun currentFix(context: Context, reason: String): Pair<Double, Double>? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            AppLogger.log(context, LogCategory.GPS, "Ping ($reason) skipped — no fine-location permission")
            return null
        }
        return suspendCancellableCoroutine { cont ->
            val request = CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_HIGH_ACCURACY).build()
            try {
                LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(request, null)
                    .addOnCompleteListener { task ->
                        val loc = if (task.isSuccessful) task.result else null
                        if (loc == null) AppLogger.log(context, LogCategory.GPS, "Ping ($reason) — no location available")
                        if (cont.isActive) cont.resume(loc?.let { it.latitude to it.longitude })
                    }
            } catch (e: SecurityException) {
                AppLogger.log(context, LogCategory.ERROR, "Ping ($reason) SecurityException: ${e.message}")
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /** Writes a fix to the active web link. Null when no link is live. */
    suspend fun writeToShareLink(
        context: Context, repo: BuddyRepository, lat: Double, lon: Double, atMs: Long
    ): BuddyResult<Unit>? {
        val prefs = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString(BuddyConstants.PREFS_ACTIVE_SHARE_TOKEN, null) ?: return null
        // Passed verbatim, never recomputed, so the write-once rule's equality holds.
        val expiresAt = prefs.getLong(BuddyConstants.PREFS_ACTIVE_SHARE_EXPIRES_AT, 0L)
        val validity = ShareLinkValidity.decide(
            hasToken = true, expiresAtMs = expiresAt, revoked = false, nowMs = atMs
        )
        if (!validity.readable) return null
        val label = prefs.getString(BuddyConstants.PREFS_ACTIVE_SHARE_LABEL, null)
        return repo.writeShareFix(token, lat, lon, atMs, expiresAt, label)
    }
}
