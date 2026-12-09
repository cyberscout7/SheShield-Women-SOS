package com.sheshield.sos.data.remote.dto

import com.google.gson.annotations.SerializedName

/** JSON body POSTed to the alert server (control-room / backend). */
data class SosAlertRequest(
    @SerializedName("event_id") val eventId: Long,
    @SerializedName("user_name") val userName: String,
    @SerializedName("source") val source: String,
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?,
    @SerializedName("maps_link") val mapsLink: String?,
    @SerializedName("battery") val battery: Int?,
    @SerializedName("timestamp") val timestamp: Long,
    @SerializedName("contacts_notified") val contactsNotified: Int,
)

/** Generic response - httpbin.org echoes our JSON back in "json". */
data class SosAlertResponse(
    @SerializedName("json") val echoed: SosAlertRequest? = null,
    @SerializedName("url") val url: String? = null,
)

/** OpenStreetMap Nominatim reverse-geocoding response (subset). */
data class ReverseGeocodeResponse(
    @SerializedName("display_name") val displayName: String? = null,
    @SerializedName("address") val address: Address? = null,
) {
    data class Address(
        @SerializedName("road") val road: String? = null,
        @SerializedName("suburb") val suburb: String? = null,
        @SerializedName("city") val city: String? = null,
        @SerializedName("town") val town: String? = null,
        @SerializedName("state") val state: String? = null,
        @SerializedName("postcode") val postcode: String? = null,
    )

    /** Short, human-friendly address built with scope functions + null-safety. */
    fun shortAddress(): String? = address?.run {
        listOfNotNull(road, suburb, city ?: town, state).distinct().joinToString(", ").ifBlank { null }
    } ?: displayName
}
