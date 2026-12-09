package com.sheshield.sos.core

/**
 * Which runtime permissions to ask for on a given Android version.
 * Takes the SDK int as a parameter (instead of reading Build.VERSION directly)
 * so every API-level branch is covered by JUnit tests.
 *
 *  API 23+  runtime permissions introduced (location, SMS, phone, mic)
 *  API 29+  background location split out (we deliberately do NOT request it:
 *           a foreground service with type=location keeps "while-in-use" access)
 *  API 33+  POST_NOTIFICATIONS becomes a runtime permission
 *  API 34+  FGS types need FOREGROUND_SERVICE_* (normal, install-time permissions)
 */
object PermissionPolicy {

    const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
    const val COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"
    const val SEND_SMS = "android.permission.SEND_SMS"
    const val CALL_PHONE = "android.permission.CALL_PHONE"
    const val READ_PHONE_STATE = "android.permission.READ_PHONE_STATE"
    const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
    const val CAMERA = "android.permission.CAMERA"
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

    data class PermissionInfo(val permission: String, val title: String, val why: String, val critical: Boolean)

    fun required(sdkInt: Int): List<PermissionInfo> = buildList {
        if (sdkInt < 23) return@buildList // install-time permissions only (pre-Marshmallow)
        add(PermissionInfo(FINE_LOCATION, "Precise location", "Put your exact location in SOS messages", critical = true))
        add(PermissionInfo(COARSE_LOCATION, "Approximate location", "Fallback location when GPS is weak", critical = true))
        add(PermissionInfo(SEND_SMS, "Send SMS", "Alert contacts even without internet", critical = true))
        add(PermissionInfo(CALL_PHONE, "Phone calls", "Auto-call your contact during an SOS", critical = false))
        add(PermissionInfo(READ_PHONE_STATE, "SIM selection", "Call instantly on dual-SIM phones (no SIM chooser)", critical = false))
        add(PermissionInfo(RECORD_AUDIO, "Microphone", "Record audio evidence during an SOS", critical = false))
        add(PermissionInfo(CAMERA, "Camera", "Capture photo and video evidence during an SOS", critical = false))
        if (sdkInt >= 33) {
            add(PermissionInfo(POST_NOTIFICATIONS, "Notifications", "Show Guardian / SOS status and fake calls", critical = false))
        }
    }

    /** Foreground-service types are only passed to startForeground() on API 29+. */
    fun supportsTypedForegroundService(sdkInt: Int) = sdkInt >= 29

    /** specialUse FGS type exists from API 34. */
    fun supportsSpecialUseFgs(sdkInt: Int) = sdkInt >= 34

    fun missing(sdkInt: Int, isGranted: (String) -> Boolean): List<PermissionInfo> =
        required(sdkInt).filterNot { isGranted(it.permission) }
}
