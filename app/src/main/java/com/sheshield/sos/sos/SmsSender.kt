package com.sheshield.sos.sos

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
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
class SmsSender(private val context: Context, private val sims: SimSelector) {

    data class Report(val sent: Int, val failed: Int)

    /** Which SIM to send from (0 = auto, 1 = SIM 1, 2 = SIM 2). */
    @Volatile var simChoice: Int = 0

    @Suppress("DEPRECATION")
    private val smsManager: SmsManager?
        get() = runCatching {
            val subId = sims.smsSubscriptionId(simChoice)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                if (subId != null) base.createForSubscriptionId(subId) else base
            } else if (subId != null) {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            } else {
                SmsManager.getDefault()
            }
        }.getOrNull()

    val canSendDirectly: Boolean
        get() = context.hasPermission(PermissionPolicy.SEND_SMS) && smsManager != null

    /**
     * SYLLABUS: Structured concurrency. One coroutine per contact (async) inside
     * supervisorScope, so one failing number does not cancel the others.
     */
    suspend fun sendToAll(numbers: List<String>, message: String): Report = withContext(Dispatchers.IO) {
        if (!canSendDirectly || numbers.isEmpty()) return@withContext Report(0, numbers.size)
        val manager = smsManager ?: return@withContext Report(0, numbers.size)
        val results = supervisorScope {
            numbers.distinct().map { number -> async { sendOne(manager, number, message) } }.awaitAll()
        }
        Report(sent = results.count { it }, failed = results.count { !it })
    }

    /** Blocking, fire-and-forget send used by the shutdown receiver (a few seconds left). */
    fun sendImmediately(numbers: List<String>, message: String): Int {
        if (!canSendDirectly) return 0
        val manager = smsManager ?: return 0
        return numbers.distinct().count { sendOne(manager, it, message) }
    }

    private fun sendOne(manager: SmsManager, number: String, message: String): Boolean = try {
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
