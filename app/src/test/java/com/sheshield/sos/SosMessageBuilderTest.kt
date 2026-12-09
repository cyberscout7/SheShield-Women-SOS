package com.sheshield.sos

import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.SosMessageBuilder
import com.sheshield.sos.core.toMapsLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosMessageBuilderTest {

    private val point = GeoPoint(17.385044, 78.486671, accuracyMeters = 12.7f)

    @Test fun `maps link uses 6 decimals and dot separator`() =
        assertEquals("https://maps.google.com/?q=17.385044,78.486671", point.toMapsLink())

    @Test fun `message contains name, template, link, accuracy and battery`() {
        val msg = SosMessageBuilder.build("Priya", "Help me!", point, batteryPercent = 23, now = 0L)
        assertTrue(msg.startsWith("SOS from Priya: Help me!"))
        assertTrue(msg.contains(point.toMapsLink()))
        assertTrue(msg.contains("(acc 12m)"))
        assertTrue(msg.contains("Battery: 23%"))
    }

    @Test fun `missing location is stated clearly`() {
        val msg = SosMessageBuilder.build("Priya", "Help", location = null, batteryPercent = null)
        assertTrue(msg.contains("Location: unavailable"))
        assertFalse(msg.contains("Battery"))
    }

    @Test fun `blank name and template fall back to defaults`() {
        val msg = SosMessageBuilder.build("", "  ", point, null)
        assertTrue(msg.startsWith("SOS from Your contact: ${SosMessageBuilder.DEFAULT_TEMPLATE}"))
    }

    @Test fun `update messages are labelled as live updates`() {
        val msg = SosMessageBuilder.build("Priya", "x", point, null, isUpdate = true)
        assertTrue(msg.startsWith("SOS LIVE UPDATE from Priya"))
    }

    @Test fun `first SMS segment includes the maps link`() {
        val msg = SosMessageBuilder.build("Priya", SosMessageBuilder.DEFAULT_TEMPLATE, point, 80)
        val firstSegment = msg.take(160)
        assertTrue("link should be in the first 160 chars", firstSegment.contains(point.toMapsLink()))
    }

    @Test fun `message is plain GSM-7 friendly ASCII so SMS segments stay 160 chars`() {
        val msg = SosMessageBuilder.build("Priya", SosMessageBuilder.DEFAULT_TEMPLATE, point, 50)
        assertTrue(msg.all { it.code in 10..126 })
    }
}
