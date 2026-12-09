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

    /** [error] is a plain-language reason shown in History when any SMS fails. */
    data class Report(val sent: Int, val failed: Int, val error: String? = null)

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
        if (numbers.isEmpty()) return@withContext Report(0, 0, "No emergency contacts")
        if (!context.hasPermission(PermissionPolicy.SEND_SMS)) {
            // Usually Android 13+ "restricted setting": the APK was installed from a file.
            openComposer(numbers, message)
            return@withContext Report(0, numbers.size, BLOCKED_REASON)
        }
        val manager = smsManager ?: return@withContext Report(0, numbers.size, "No SIM / SMS service available").also { openComposer(numbers, message) }
        lastError = null
        val results = supervisorScope {
            numbers.distinct().map { number -> async { sendOne(manager, number, message) } }.awaitAll()
        }
        val failed = results.count { !it }
        Report(sent = results.count { it }, failed = failed, error = if (failed > 0) lastError ?: "SIM refused the SMS" else null)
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
        lastError = BLOCKED_REASON
        Log.e(TAG, "SMS permission revoked", e); false
    } catch (e: Exception) {
        lastError = "SMS to $number failed: ${e.message ?: e.javaClass.simpleName}"
        Log.e(TAG, "SMS to $number failed", e); false
    }

    @Volatile private var lastError: String? = null
    private var lastComposerAt = 0L

    /**
     * Fallback when the app may not send SMS itself: open the phone's SMS app with
     * every contact and the message (with the location link) already filled in, so
     * one tap on Send still alerts everyone. Also posted as a notification, because
     * Android may block opening a screen from the background.
     */
    fun openComposer(numbers: List<String>, message: String) {
        val intent = composerIntent(numbers, message)
        // The notification always carries the newest message (e.g. latest location)...
        com.sheshield.sos.service.NotificationHelper.smsFallback(context, intent)
        // ...but the SMS app is only popped up at most every 10 minutes, so live updates don't keep interrupting.
        val now = System.currentTimeMillis()
        if (now - lastComposerAt < 10 * 60_000) return
        lastComposerAt = now
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val TAG = "SmsSender"
        const val BLOCKED_REASON = "SMS permission blocked by Android (restricted setting). Open Safety setup to fix."

        fun composerIntent(numbers: List<String>, message: String): android.content.Intent =
            android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + numbers.distinct().joinToString(";")))
                .putExtra("sms_body", message)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
