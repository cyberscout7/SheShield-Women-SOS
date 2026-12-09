package com.sheshield.sos

import com.sheshield.sos.core.PermissionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies the per-API-level permission matrix from Android 5 to Android 16. */
class PermissionPolicyTest {

    private fun perms(sdk: Int) = PermissionPolicy.required(sdk).map { it.permission }

    @Test fun `pre-marshmallow needs no runtime permissions`() = assertTrue(perms(22).isEmpty())

    @Test fun `api 23 to 32 asks location sms call mic but not notifications`() {
        for (sdk in 23..32) {
            val p = perms(sdk)
            assertTrue(PermissionPolicy.FINE_LOCATION in p)
            assertTrue(PermissionPolicy.SEND_SMS in p)
            assertTrue(PermissionPolicy.CALL_PHONE in p)
            assertTrue(PermissionPolicy.RECORD_AUDIO in p)
            assertTrue(PermissionPolicy.CAMERA in p)
            assertFalse("sdk $sdk", PermissionPolicy.POST_NOTIFICATIONS in p)
        }
    }

    @Test fun `api 33 plus also asks notifications`() {
        for (sdk in 33..36) assertTrue(PermissionPolicy.POST_NOTIFICATIONS in perms(sdk))
    }

    @Test fun `background location is never requested`() {
        for (sdk in 21..36) assertFalse(perms(sdk).any { it.contains("BACKGROUND") })
    }

    @Test fun `foreground service type flags by api`() {
        assertFalse(PermissionPolicy.supportsTypedForegroundService(28))
        assertTrue(PermissionPolicy.supportsTypedForegroundService(29))
        assertFalse(PermissionPolicy.supportsSpecialUseFgs(33))
        assertTrue(PermissionPolicy.supportsSpecialUseFgs(34))
    }

    @Test fun `missing filters out granted permissions`() {
        val granted = setOf(PermissionPolicy.FINE_LOCATION, PermissionPolicy.COARSE_LOCATION, PermissionPolicy.SEND_SMS)
        val missing = PermissionPolicy.missing(34) { it in granted }.map { it.permission }
        assertEquals(
            listOf(PermissionPolicy.CALL_PHONE, PermissionPolicy.READ_PHONE_STATE, PermissionPolicy.RECORD_AUDIO, PermissionPolicy.CAMERA, PermissionPolicy.POST_NOTIFICATIONS),
            missing,
        )
    }
}
