package com.sheshield.sos

import com.sheshield.sos.core.CallChainPolicy
import com.sheshield.sos.core.CallTarget
import com.sheshield.sos.core.CallTargetResolver
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.LiveUpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSosLogicTest {

    // ---------------- who gets the automatic call

    @Test fun `primary contact is called when contacts exist`() =
        assertEquals("+919000000001", CallTargetResolver.resolve(CallTarget.PRIMARY_CONTACT, listOf("+919000000001", "+919000000002"), "112"))

    @Test fun `no contacts falls back to emergency number`() =
        assertEquals("112", CallTargetResolver.resolve(CallTarget.PRIMARY_CONTACT, emptyList(), "112"))

    @Test fun `emergency target ignores contacts`() =
        assertEquals("100", CallTargetResolver.resolve(CallTarget.EMERGENCY_NUMBER, listOf("+919000000001"), "100"))

    @Test fun `blank emergency number defaults to 112`() =
        assertEquals("112", CallTargetResolver.resolve(CallTarget.EMERGENCY_NUMBER, emptyList(), ""))

    @Test fun `all contacts are called in primary-first order without duplicates`() =
        assertEquals(
            listOf("+919000000001", "+919000000002"),
            CallTargetResolver.resolveAll(CallTarget.ALL_CONTACTS, listOf("+919000000001", "+919000000002", "+919000000001"), "112"),
        )

    @Test fun `all contacts with none saved calls the emergency number`() =
        assertEquals(listOf("112"), CallTargetResolver.resolveAll(CallTarget.ALL_CONTACTS, emptyList(), "112"))

    @Test fun `short calls move to the next contact, long calls stop the chain`() {
        assertTrue(CallChainPolicy.shouldCallNext(8_000))   // not answered / rejected
        assertFalse(CallChainPolicy.shouldCallNext(90_000)) // answered and talked
    }

    // ---------------- live location while moving

    private val start = GeoPoint(17.385000, 78.486700)
    private val moved150m = GeoPoint(17.386350, 78.486700) // ~150 m north
    private val moved20m = GeoPoint(17.385180, 78.486700)  // ~20 m north
    private val policy = LiveUpdatePolicy(minGapMillis = 60_000, maxGapMillis = 120_000, moveMeters = 100.0)

    @Test fun `distance is computed with haversine`() {
        val d = LiveUpdatePolicy.distanceMeters(start, moved150m)
        assertTrue("was $d", d in 145.0..155.0)
    }

    @Test fun `moving victim triggers an update after the minimum gap`() {
        assertFalse(policy.shouldSend(start, 0, moved150m, now = 30_000)) // too soon, avoid SMS spam
        assertTrue(policy.shouldSend(start, 0, moved150m, now = 61_000))
    }

    @Test fun `small movement waits for the heartbeat`() {
        assertFalse(policy.shouldSend(start, 0, moved20m, now = 90_000))
        assertTrue(policy.shouldSend(start, 0, moved20m, now = 121_000))
    }

    @Test fun `unknown starting point sends once min gap passed`() {
        assertFalse(policy.shouldSend(null, 0, start, now = 10_000))
        assertTrue(policy.shouldSend(null, 0, start, now = 60_000))
    }
}
