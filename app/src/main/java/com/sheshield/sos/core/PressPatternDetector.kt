package com.sheshield.sos.core

/**
 * Detects "N presses within a time window" (power button / volume key gestures).
 * Each call to [onPress] returns true exactly when the pattern completes.
 *
 * Pure logic (time is passed in) -> deterministic JUnit tests.
 */
class PressPatternDetector(
    private val requiredPresses: Int = 4,
    private val windowMillis: Long = 3_000L,
) {
    private val timestamps = ArrayDeque<Long>()

    fun onPress(nowMillis: Long): Boolean {
        timestamps.addLast(nowMillis)
        // drop presses that fell out of the window
        while (timestamps.isNotEmpty() && nowMillis - timestamps.first() > windowMillis) {
            timestamps.removeFirst()
        }
        return if (timestamps.size >= requiredPresses) {
            timestamps.clear() // reset so the gesture doesn't re-fire on press N+1
            true
        } else false
    }

    fun reset() = timestamps.clear()
}
