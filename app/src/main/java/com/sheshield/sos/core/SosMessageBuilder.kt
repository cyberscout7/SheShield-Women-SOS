package com.sheshield.sos.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Plain data holder so the builder never touches android.location.Location (testable). */
data class GeoPoint(val latitude: Double, val longitude: Double, val accuracyMeters: Float? = null, val timeMillis: Long = 0L)

/** SYLLABUS: Extension function + string templates. */
fun GeoPoint.toMapsLink(): String =
    "https://maps.google.com/?q=%.6f,%.6f".format(Locale.US, latitude, longitude)

/**
 * Builds the SMS text. Keeps the first part under 160 chars where possible so the
 * Maps link arrives in the first SMS segment even on old feature-phone networks.
 */
object SosMessageBuilder {

    const val DEFAULT_TEMPLATE = "EMERGENCY! I need help. Please call me or 112."

    fun build(
        userName: String,
        template: String,
        location: GeoPoint?,
        batteryPercent: Int?,
        isUpdate: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): String = buildString {
        val name = userName.ifBlank { "Your contact" }
        append(if (isUpdate) "SOS LIVE UPDATE from $name: " else "SOS from $name: ")
        append(template.ifBlank { DEFAULT_TEMPLATE }.trim())
        append('\n')
        if (location != null) {
            append("Location: ").append(location.toMapsLink())
            location.accuracyMeters?.let { append(" (acc ${it.toInt()}m)") }
        } else {
            append("Location: unavailable (GPS off). Call me!")
        }
        append('\n')
        append("Time: ").append(SimpleDateFormat("dd MMM HH:mm", Locale.ENGLISH).format(Date(now)))
        batteryPercent?.let { append(" | Battery: $it%") }
    }

    /** Sent when the phone is being switched off / restarted during an SOS. */
    fun powerOffMessage(userName: String, location: GeoPoint?, restarted: Boolean): String = buildString {
        val name = userName.ifBlank { "Your contact" }
        append(
            if (restarted) "SOS ALERT: $name's phone was SWITCHED OFF and restarted during an emergency. "
            else "SOS ALERT: $name's phone is being SWITCHED OFF during an emergency! "
        )
        append("Last location: ").append(location?.toMapsLink() ?: "unknown").append(" Call 112 now.")
    }

    fun powerMenuMessage(userName: String, location: GeoPoint?): String =
        "SOS ALERT: someone opened the power menu on ${userName.ifBlank { "your contact" }}'s phone (may switch it off). " +
            "Last location: ${location?.toMapsLink() ?: "unknown"}"

    fun safeMessage(userName: String): String =
        "${userName.ifBlank { "Your contact" }} is SAFE now. The SOS alert has been cancelled. Thank you."
}
