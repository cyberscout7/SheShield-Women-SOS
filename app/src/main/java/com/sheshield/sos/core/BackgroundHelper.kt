package com.sheshield.sos.core

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Chinese-OEM ROMs (ColorOS / OxygenOS / realme UI, MIUI, Funtouch, EMUI) kill
 * background services aggressively. Guardian mode needs:
 *  1. Battery-optimisation exemption (standard Android API, API 23+)
 *  2. "Auto-start" / "Allow background activity" (OEM-specific screen)
 */
object BackgroundHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** System dialog "Let app always run in background?" */
    @SuppressLint("BatteryLife") // a personal-safety app is an accepted use case
    fun batteryExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

    val manufacturer: String get() = Build.MANUFACTURER.lowercase()

    val isAggressiveOem: Boolean
        get() = manufacturer in setOf("oppo", "realme", "oneplus", "xiaomi", "redmi", "poco", "vivo", "iqoo", "huawei", "honor", "samsung")

    /** Human-readable steps for the current phone brand. */
    fun autostartHint(): String = when (manufacturer) {
        "oppo", "realme", "oneplus" ->
            "Settings > Apps > SheShield SOS > Battery usage: turn ON \"Allow background activity\" and \"Allow auto launch\". " +
                "Also lock the app in Recents (swipe down on its card)."
        "xiaomi", "redmi", "poco" ->
            "Settings > Apps > SheShield SOS: turn ON \"Autostart\", and set Battery saver to \"No restrictions\"."
        "vivo", "iqoo" ->
            "Settings > Battery > Background power consumption: allow SheShield SOS. i Manager > App manager > Autostart: ON."
        "huawei", "honor" ->
            "Settings > Battery > App launch > SheShield SOS: turn OFF \"Manage automatically\" and allow all three options."
        "samsung" ->
            "Settings > Battery > Background usage limits: remove SheShield SOS from \"Sleeping apps\"."
        else -> "Settings > Apps > SheShield SOS > Battery: set to \"Unrestricted\"."
    }

    /** Known OEM auto-start screens, tried in order; falls back to the app-details page. */
    fun autostartIntents(context: Context): List<Intent> = listOf(
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
    ).map { Intent().setComponent(it) } +
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** Opens the first auto-start screen that exists on this phone. */
    fun openAutostartSettings(context: Context): Boolean = autostartIntents(context).any { intent ->
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
