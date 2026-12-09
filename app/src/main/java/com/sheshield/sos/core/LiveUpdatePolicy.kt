package com.sheshield.sos.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Decides when to send the next live-location SMS while SOS is active.
 *
 *  - Victim is MOVING (>= [moveMeters] from the last shared point): send as soon as
 *    [minGapMillis] has passed, so contacts can follow her route.
 *  - Victim is STILL: send a heartbeat every [maxGapMillis] anyway.
 *
 * Pure logic -> unit-tested.
 */
class LiveUpdatePolicy(
    private val minGapMillis: Long = 60_000,
    private val maxGapMillis: Long = 120_000,
    private val moveMeters: Double = 100.0,
) {
    fun shouldSend(lastSent: GeoPoint?, lastSentAt: Long, current: GeoPoint, now: Long): Boolean {
        val elapsed = now - lastSentAt
        if (lastSent == null) return elapsed >= minGapMillis
        if (elapsed >= maxGapMillis) return true
        return elapsed >= minGapMillis && distanceMeters(lastSent, current) >= moveMeters
    }

    companion object {
        /** Haversine distance in metres. */
        fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(b.latitude - a.latitude)
            val dLng = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLng / 2) * sin(dLng / 2)
            return 2 * r * atan2(sqrt(h), sqrt(1 - h))
        }
    }
}
