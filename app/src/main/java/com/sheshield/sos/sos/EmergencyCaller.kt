package com.sheshield.sos.sos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission

/**
 * Places a call. TelecomManager.placeCall (API 23+) works even from a
 * background service, where starting an ACTION_CALL activity is blocked on Android 10+.
 */
class EmergencyCaller(private val context: Context, private val sims: SimSelector) {

    fun call(number: String, simChoice: Int = 0): Boolean = placeDirect(number, simChoice) || openDialer(number)

    /** Places the call straight away (no UI). false if CALL_PHONE is missing or refused. */
    fun placeDirect(number: String, simChoice: Int = 0): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        if (context.hasPermission(PermissionPolicy.CALL_PHONE)) {
            try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                val extras = Bundle().apply {
                    sims.callAccount(simChoice)?.let { putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
                }
                telecom.placeCall(uri, extras)
                return true
            } catch (e: SecurityException) {
                Log.w("EmergencyCaller", "placeCall denied", e)
            }
        }
        return false
    }

    /** No permission needed: opens the dialer with the number pre-filled. */
    fun openDialer(number: String): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}
