package com.sheshield.sos.sos

import android.content.Context
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.sheshield.sos.core.CallChainPolicy
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Calls emergency contacts one after another. When a call ends quickly (not
 * answered / rejected) the next contact is called; a long call means someone
 * answered, so the chain stops. Needs READ_PHONE_STATE to observe the call state;
 * without it only the first contact is called.
 */
class CallChain(private val context: Context, private val caller: EmergencyCaller) {

    private val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    suspend fun run(numbers: List<String>, simChoice: Int, onCalling: (String) -> Unit) {
        for ((index, number) in numbers.withIndex()) {
            onCalling(number)
            if (!caller.placeDirect(number, simChoice)) {
                // No CALL_PHONE permission: open the dialer once, the user taps call.
                if (index == 0) caller.openDialer(number)
                return
            }
            val duration = awaitCallDuration() ?: return // can't observe calls -> stop after one
            if (!CallChainPolicy.shouldCallNext(duration)) return
            delay(2_000) // let the radio settle before the next call
        }
    }

    /** Waits for the call we placed to start and end. @return its length, or null if not observable. */
    private suspend fun awaitCallDuration(): Long? {
        val canObserve = Build.VERSION.SDK_INT < 31 || context.hasPermission(PermissionPolicy.READ_PHONE_STATE)
        if (!canObserve) return null
        val states = callStates()
        val started = withTimeoutOrNull(20_000) { states.first { it == TelephonyManager.CALL_STATE_OFFHOOK } } ?: return null
        val startAt = System.currentTimeMillis()
        withTimeoutOrNull(10 * 60_000L) { states.first { it == TelephonyManager.CALL_STATE_IDLE } }
        return if (started == TelephonyManager.CALL_STATE_OFFHOOK) System.currentTimeMillis() - startAt else null
    }

    @Suppress("DEPRECATION")
    private fun callStates(): Flow<Int> = callbackFlow {
        if (Build.VERSION.SDK_INT >= 31) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) { trySend(state) }
            }
            telephony.registerTelephonyCallback(ContextCompat.getMainExecutor(context), cb)
            awaitClose { telephony.unregisterTelephonyCallback(cb) }
        } else {
            val listener = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) { trySend(state) }
            }
            telephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            awaitClose { telephony.listen(listener, PhoneStateListener.LISTEN_NONE) }
        }
    }
}
