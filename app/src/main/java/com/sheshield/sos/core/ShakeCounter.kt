package com.sheshield.sos.core

import kotlin.math.sqrt

/**
 * Turns raw accelerometer readings into a "strong shake" decision.
 * gForce = |a| / g. A shake "event" is gForce above [threshold]; [shakesNeeded]
 * events inside [windowMillis] (with [debounceMillis] between them) => SOS.
 */
class ShakeCounter(
    var threshold: Float = 2.7f,
    private val shakesNeeded: Int = 3,
    private val windowMillis: Long = 1_500L,
    private val debounceMillis: Long = 250L,
) {
    private var firstShakeAt = 0L
    private var lastShakeAt = NEVER
    private var count = 0

    fun gForce(x: Float, y: Float, z: Float, gravity: Float = 9.80665f): Float =
        sqrt(x * x + y * y + z * z) / gravity

    /** @return true when the shake gesture is complete. */
    fun onReading(x: Float, y: Float, z: Float, nowMillis: Long): Boolean {
        if (gForce(x, y, z) < threshold) return false
        if (lastShakeAt != NEVER && nowMillis - lastShakeAt < debounceMillis) return false
        if (count == 0 || nowMillis - firstShakeAt > windowMillis) {
            firstShakeAt = nowMillis
            count = 0
        }
        lastShakeAt = nowMillis
        count++
        return if (count >= shakesNeeded) {
            count = 0
            true
        } else false
    }

    private companion object { const val NEVER = Long.MIN_VALUE }
}
