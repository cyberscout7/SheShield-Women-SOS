package com.sheshield.sos

import com.sheshield.sos.core.Outcome
import com.sheshield.sos.core.outcomeOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutcomeTest {

    @Test fun `success maps value`() {
        val o: Outcome<Int> = Outcome.Success(2)
        assertEquals(Outcome.Success(4), o.map { it * 2 })
    }

    @Test fun `failure stays failure after map`() {
        val o: Outcome<Int> = Outcome.Failure("boom")
        val mapped = o.map { it * 2 }
        assertTrue(mapped is Outcome.Failure)
        assertNull(mapped.getOrNull())
    }

    @Test fun `outcomeOf catches exceptions`() {
        val o = outcomeOf { error("network down") }
        assertEquals("network down", (o as Outcome.Failure).reason)
    }

    @Test(expected = kotlinx.coroutines.CancellationException::class)
    fun `outcomeOf never swallows cancellation`() {
        outcomeOf { throw kotlinx.coroutines.CancellationException("cancelled") }
    }
}
