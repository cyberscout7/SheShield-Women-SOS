package com.sheshield.sos.sos

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission

/**
 * Dual-SIM phones show a "Which SIM?" chooser when no default calling SIM is set,
 * which costs precious seconds in an emergency. We always hand Telecom an explicit
 * SIM, so the call starts immediately.
 *
 * Choice (Settings > SIM for SOS):
 *  0 = Auto   -> the phone's default calling SIM, else the default SMS/voice SIM, else SIM 1
 *  1 = SIM 1, 2 = SIM 2
 *
 * Needs READ_PHONE_STATE to list SIMs; without it Android's default behaviour is used.
 */
class SimSelector(private val context: Context) {

    private val telecom get() = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    private val subs get() = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager

    private val canRead get() = context.hasPermission(PermissionPolicy.READ_PHONE_STATE)

    /** Active SIMs ordered by slot (SIM 1 first). */
    @SuppressLint("MissingPermission")
    fun activeSims(): List<Int> = if (!canRead) emptyList() else runCatching {
        subs.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }.map { it.subscriptionId }
    }.getOrDefault(emptyList())

    /** Subscription id for SMS, or null to let the system decide. */
    fun smsSubscriptionId(choice: Int): Int? {
        val sims = activeSims()
        if (choice in 1..2) sims.getOrNull(choice - 1)?.let { return it }
        val defaultVoice = if (android.os.Build.VERSION.SDK_INT >= 24) SubscriptionManager.getDefaultVoiceSubscriptionId()
        else SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val preferred = listOf(SubscriptionManager.getDefaultSmsSubscriptionId(), defaultVoice)
            .firstOrNull { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID && (sims.isEmpty() || it in sims) }
        return preferred ?: sims.firstOrNull()
    }

    /** Phone account to call from, or null to let the system decide. */
    @SuppressLint("MissingPermission")
    fun callAccount(choice: Int): PhoneAccountHandle? {
        if (!canRead) return null
        return runCatching {
            val accounts = telecom.callCapablePhoneAccounts
            if (accounts.isEmpty()) return null
            if (choice in 1..2) {
                // Match the account to the SIM in that slot (handle id is usually the subId or ICCID).
                val subId = activeSims().getOrNull(choice - 1)
                val bySub = subId?.let { id ->
                    accounts.firstOrNull { acc -> runCatching { telecom.getPhoneAccount(acc)?.let { subIdOf(it) } == id }.getOrDefault(false) }
                }
                bySub ?: accounts.getOrNull(choice - 1)
            } else {
                telecom.getDefaultOutgoingPhoneAccount("tel")
                    ?: smsSubscriptionId(0)?.let { id ->
                        accounts.firstOrNull { acc -> runCatching { telecom.getPhoneAccount(acc)?.let { subIdOf(it) } == id }.getOrDefault(false) }
                    }
                    ?: accounts.first()
            }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun subIdOf(account: android.telecom.PhoneAccount): Int? =
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            (context.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager)
                .getSubscriptionId(account.accountHandle).takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
        } else {
            account.accountHandle.id.toIntOrNull()
        }
}
