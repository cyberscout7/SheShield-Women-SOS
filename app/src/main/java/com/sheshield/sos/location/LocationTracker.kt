package com.sheshield.sos.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.hasLocationPermission
import com.sheshield.sos.core.toGeoPoint
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Location with two engines:
 *  1. Fused Location Provider (Google Play services) - fast, battery friendly.
 *  2. Plain android.location.LocationManager - works on devices WITHOUT Play
 *     services (Huawei, AOSP builds) and fully offline (GPS needs no internet).
 */
@SuppressLint("MissingPermission") // every public method checks hasLocationPermission() first
class LocationTracker(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(appContext) }

    private val hasPlayServices: Boolean by lazy {
        runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    val isLocationEnabled: Boolean
        get() = runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)

    /** One-shot fix with a timeout; falls back to the best last-known location. */
    suspend fun currentLocation(timeoutMillis: Long = 12_000): GeoPoint? {
        if (!appContext.hasLocationPermission()) return null
        val fresh: Location? = withTimeoutOrNull(timeoutMillis) {
            if (hasPlayServices) {
                runCatching {
                    val cts = CancellationTokenSource()
                    try {
                        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
                    } finally {
                        cts.cancel() // stops the GPS request if we timed out
                    }
                }.getOrNull()
            } else null
        }
        return (fresh ?: lastKnown())?.toGeoPoint()
    }

    /** Instant answer: last known fix if it is younger than [maxAgeMillis], else null. */
    suspend fun recentLocation(maxAgeMillis: Long): GeoPoint? {
        if (!appContext.hasLocationPermission()) return null
        val l = lastKnown() ?: return null
        return l.takeIf { System.currentTimeMillis() - it.time <= maxAgeMillis }?.toGeoPoint()
    }

    private suspend fun lastKnown(): Location? {
        if (hasPlayServices) {
            runCatching { fused.lastLocation.await() }.getOrNull()?.let { return it }
        }
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> runCatching { locationManager.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /**
     * SYLLABUS: callbackFlow - converts a callback API into a cold Flow.
     * Updates stop automatically when the collector's coroutine is cancelled (awaitClose).
     */
    fun updates(intervalMillis: Long): Flow<GeoPoint> {
        if (!appContext.hasLocationPermission()) return emptyFlow()
        return if (hasPlayServices) fusedUpdates(intervalMillis) else managerUpdates(intervalMillis)
    }

    private fun fusedUpdates(intervalMillis: Long): Flow<GeoPoint> = callbackFlow {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
            .setMinUpdateIntervalMillis(intervalMillis / 2)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it.toGeoPoint()) }
            }
        }
        fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { Log.w(TAG, "fused updates failed", it) }
        awaitClose { fused.removeLocationUpdates(callback) }
    }

    private fun managerUpdates(intervalMillis: Long): Flow<GeoPoint> = callbackFlow {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location.toGeoPoint())
            }
            // Required on API < 30 where these were abstract.
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
        providers.forEach { p ->
            runCatching { locationManager.requestLocationUpdates(p, intervalMillis, 0f, listener, Looper.getMainLooper()) }
        }
        awaitClose { locationManager.removeUpdates(listener) }
    }

    private companion object { const val TAG = "LocationTracker" }
}
