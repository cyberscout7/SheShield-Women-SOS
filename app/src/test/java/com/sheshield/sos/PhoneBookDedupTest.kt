package com.sheshield.sos

import com.sheshield.sos.core.PhoneBookDedup
import com.sheshield.sos.core.PhoneBookEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneBookDedupTest {

    @Test fun `same person synced from several accounts appears once`() {
        val rows = listOf(
            PhoneBookEntry("Mom", "98765 43210"),       // Google
            PhoneBookEntry("Mom", "+919876543210"),     // WhatsApp
            PhoneBookEntry("Mom", "09876543210"),       // SIM
            PhoneBookEntry("Mom", "+91 98765-43210"),   // Truecaller
            PhoneBookEntry("Dad", "9123456789"),
        )
        val result = PhoneBookDedup.dedupe(rows)
        assertEquals(listOf("Dad", "Mom"), result.map { it.name })
        assertEquals("+919876543210", result.first { it.name == "Mom" }.phone)
    }

    @Test fun `blank numbers are dropped and blank names show the number`() {
        val result = PhoneBookDedup.dedupe(listOf(PhoneBookEntry("X", ""), PhoneBookEntry("", "9000000001")))
        assertEquals(listOf(PhoneBookEntry("+919000000001", "+919000000001")), result)
    }

    @Test fun `search matches name or digits`() {
        val list = PhoneBookDedup.dedupe(listOf(PhoneBookEntry("Priya", "9000000001"), PhoneBookEntry("Riya", "9111111111")))
        assertEquals(listOf("Priya", "Riya"), PhoneBookDedup.search(list, "riya").map { it.name })
        assertEquals(listOf("Riya"), PhoneBookDedup.search(list, "9111").map { it.name })
        assertEquals(2, PhoneBookDedup.search(list, "  ").size)
    }
}
