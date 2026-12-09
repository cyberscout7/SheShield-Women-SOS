package com.sheshield.sos.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Build

/**
 * Tiny copy of the active-SOS data in DEVICE-PROTECTED storage, which is readable
 * right after a reboot even before the phone is unlocked (Direct Boot). Room and
 * DataStore live in credential-encrypted storage and are locked until the PIN is entered.
 */
object DirectBootStore {

    private fun prefs(context: Context): SharedPreferences {
        val storage = if (Build.VERSION.SDK_INT >= 24) context.createDeviceProtectedStorageContext() else context
        return storage.getSharedPreferences("sos_direct_boot", Context.MODE_PRIVATE)
    }

    data class Snapshot(
        val active: Boolean,
        val numbers: List<String>,
        val userName: String,
        val lastPoint: GeoPoint?,
        val source: String,
        val bootAlertSent: Boolean,
    )

    fun markActive(context: Context, numbers: List<String>, userName: String, source: String) {
        prefs(context).edit()
            .putBoolean("active", true)
            .putString("numbers", numbers.joinToString(","))
            .putString("name", userName)
            .putString("source", source)
            .putBoolean("boot_alert_sent", false)
            .apply()
    }

    fun updateLocation(context: Context, point: GeoPoint) {
        prefs(context).edit()
            .putString("lat", point.latitude.toString())
            .putString("lng", point.longitude.toString())
            .apply()
    }

    fun setBootAlertSent(context: Context, sent: Boolean) = prefs(context).edit().putBoolean("boot_alert_sent", sent).apply()

    fun clear(context: Context) = prefs(context).edit().clear().apply()

    fun read(context: Context): Snapshot {
        val p = prefs(context)
        val lat = p.getString("lat", null)?.toDoubleOrNull()
        val lng = p.getString("lng", null)?.toDoubleOrNull()
        return Snapshot(
            active = p.getBoolean("active", false),
            numbers = p.getString("numbers", "").orEmpty().split(',').filter { it.isNotBlank() },
            userName = p.getString("name", "").orEmpty(),
            lastPoint = if (lat != null && lng != null) GeoPoint(lat, lng) else null,
            source = p.getString("source", "").orEmpty(),
            bootAlertSent = p.getBoolean("boot_alert_sent", false),
        )
    }
}
