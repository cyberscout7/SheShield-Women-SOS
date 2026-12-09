package com.sheshield.sos.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat

/** SYLLABUS: Extension functions on Android framework types. */

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun Context.hasLocationPermission(): Boolean =
    hasPermission(PermissionPolicy.FINE_LOCATION) || hasPermission(PermissionPolicy.COARSE_LOCATION)

fun Location.toGeoPoint() = GeoPoint(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
    timeMillis = time,
)

/** Battery level without any permission (sticky broadcast on old APIs, BatteryManager on 21+). */
fun Context.batteryPercent(): Int? = runCatching {
    val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        ?: registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { i ->
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) level * 100 / scale else null
        }
}.getOrNull()

/** PendingIntent mutability flag is mandatory from API 31 and available from 23. */
val immutableFlag: Int get() = android.app.PendingIntent.FLAG_IMMUTABLE

inline fun atLeast(api: Int, block: () -> Unit) {
    if (Build.VERSION.SDK_INT >= api) block()
}
