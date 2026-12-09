package com.sheshield.sos.sos

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

/**
 * Sends SMS through the SIM - works with NO internet (offline fallback that
 * apps like T-Safe also rely on: "works on basic phones too").
 */
class SmsSender(private val context: Context) {

    data class Report(val sent: Int, val failed: Int)

    @Suppress("DEPRECATION")
    private val smsManager: SmsManager? by lazy {
        runCatching {
            // Dual-SIM phones: use the SIM chosen for SMS. If the user picked
            // "ask every time", fall back to the default voice/data SIM.
            val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
                .takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
                ?: SubscriptionManager.getDefaultSubscriptionId()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) base.createForSubscriptionId(subId) else base
            } else if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            } else {
                SmsManager.getDefault()
            }
        }.getOrNull()
    }

    val canSendDirectly: Boolean
        get() = context.hasPermission(PermissionPolicy.SEND_SMS) && smsManager != null

    /**
     * SYLLABUS: Structured concurrency. One coroutine per contact (async) inside
     * supervisorScope, so one failing number does not cancel the others.
     */
    suspend fun sendToAll(numbers: List<String>, message: String): Report = withContext(Dispatchers.IO) {
        if (!canSendDirectly || numbers.isEmpty()) return@withContext Report(0, numbers.size)
        val results = supervisorScope {
            numbers.distinct().map { number -> async { sendOne(number, message) } }.awaitAll()
        }
        Report(sent = results.count { it }, failed = results.count { !it })
    }

    private fun sendOne(number: String, message: String): Boolean = try {
        val manager = requireNotNull(smsManager)
        val parts = manager.divideMessage(message)
        if (parts.size > 1) manager.sendMultipartTextMessage(number, null, parts, null, null)
        else manager.sendTextMessage(number, null, message, null, null)
        true
    } catch (e: SecurityException) {
        Log.e(TAG, "SMS permission revoked", e); false
    } catch (e: Exception) {
        Log.e(TAG, "SMS to $number failed", e); false
    }

    private companion object { const val TAG = "SmsSender" }
}
