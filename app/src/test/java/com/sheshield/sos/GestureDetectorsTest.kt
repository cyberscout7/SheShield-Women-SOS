package com.sheshield.sos

import com.sheshield.sos.core.PressPatternDetector
import com.sheshield.sos.core.ShakeCounter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureDetectorsTest {

    // ---------------- power / volume button pattern

    @Test fun `four presses inside the window trigger`() {
        val d = PressPatternDetector(requiredPresses = 4, windowMillis = 3_000)
        assertFalse(d.onPress(0))
        assertFalse(d.onPress(500))
        assertFalse(d.onPress(1_000))
        assertTrue(d.onPress(1_500))
    }

    @Test fun `slow presses never trigger`() {
        val d = PressPatternDetector(requiredPresses = 4, windowMillis = 3_000)
        val fired = (0 until 10).map { d.onPress(it * 2_000L) }
        assertTrue(fired.none { it })
    }

    @Test fun `detector resets after firing`() {
        val d = PressPatternDetector(requiredPresses = 3, windowMillis = 1_000)
        d.onPress(0); d.onPress(100)
        assertTrue(d.onPress(200))
        assertFalse(d.onPress(300)) // fifth press must not re-fire immediately
    }

    @Test fun `old presses fall out of the window`() {
        val d = PressPatternDetector(requiredPresses = 3, windowMillis = 1_000)
        d.onPress(0); d.onPress(100)
        assertFalse(d.onPress(1_500)) // first two expired
        assertFalse(d.onPress(1_600))
        assertTrue(d.onPress(1_700))
    }

    // ---------------- shake

    @Test fun `gForce of gravity at rest is about 1`() {
        val c = ShakeCounter()
        assertEquals(1.0f, c.gForce(0f, 0f, 9.80665f), 0.001f)
    }

    @Test fun `three strong shakes inside window trigger`() {
        val c = ShakeCounter(threshold = 2.5f, shakesNeeded = 3, windowMillis = 1_500, debounceMillis = 200)
        val strong = 30f // ~3g
        assertFalse(c.onReading(strong, 0f, 0f, 0))
        assertFalse(c.onReading(strong, 0f, 0f, 300))
        assertTrue(c.onReading(strong, 0f, 0f, 600))
    }

    @Test fun `gentle movement is ignored`() {
        val c = ShakeCounter(threshold = 2.5f)
        val results = (0 until 20).map { c.onReading(12f, 3f, 2f, it * 300L) }
        assertTrue(results.none { it })
    }

    @Test fun `readings inside debounce period count once`() {
        val c = ShakeCounter(threshold = 2.5f, shakesNeeded = 3, windowMillis = 1_500, debounceMillis = 250)
        assertFalse(c.onReading(30f, 0f, 0f, 0))
        assertFalse(c.onReading(30f, 0f, 0f, 50))
        assertFalse(c.onReading(30f, 0f, 0f, 100))
        assertFalse(c.onReading(30f, 0f, 0f, 300))
        assertTrue(c.onReading(30f, 0f, 0f, 600))
    }
}
