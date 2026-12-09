package com.sheshield.sos

import com.sheshield.sos.core.PhoneValidator
import com.sheshield.sos.core.isValidPhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneValidatorTest {

    @Test fun `10 digit indian mobile gets +91 prefix`() =
        assertEquals("+919876543210", PhoneValidator.normalize("98765 43210"))

    @Test fun `leading zero is replaced by +91`() =
        assertEquals("+919876543210", PhoneValidator.normalize("09876543210"))

    @Test fun `91 prefix without plus is normalised`() =
        assertEquals("+919876543210", PhoneValidator.normalize("919876543210"))

    @Test fun `formatting characters are stripped`() =
        assertEquals("+919876543210", PhoneValidator.normalize("+91 (98765)-43210"))

    @Test fun `valid indian mobiles start with 6 to 9`() {
        assertTrue("9876543210".isValidPhone())
        assertTrue("6000000000".isValidPhone())
        assertFalse("5876543210".isValidPhone())
    }

    @Test fun `too short or junk numbers are invalid`() {
        assertFalse("12345".isValidPhone())
        assertFalse("".isValidPhone())
        assertFalse("abcdefghij".isValidPhone())
    }

    @Test fun `international numbers are accepted`() {
        assertTrue("+14155552671".isValidPhone())
        assertTrue("+447911123456".isValidPhone())
    }
}
