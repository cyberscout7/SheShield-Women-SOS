package com.sheshield.sos.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.DirectBootStore
import com.sheshield.sos.core.SosMessageBuilder
import com.sheshield.sos.service.NotificationHelper
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.sos.SimSelector
import com.sheshield.sos.sos.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * After a restart:
 *  - LOCKED_BOOT_COMPLETED (before PIN unlock): if an SOS was active when the phone
 *    went off, SMS all contacts "phone was switched off" + last location.
 *    Only device-protected storage (DirectBootStore) is touched here.
 *  - BOOT_COMPLETED (after unlock): resume the SOS (live tracking) or Guardian mode.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in BOOT_ACTIONS) return
        val unlocked = action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val snap = DirectBootStore.read(context)
                if (snap.active) {
                    if (!snap.bootAlertSent) {
                        delay(5_000) // give the SIM / radio a moment to register after boot
                        val sent = SmsSender(context, SimSelector(context)).sendImmediately(
                            snap.numbers, SosMessageBuilder.powerOffMessage(snap.userName, snap.lastPoint, restarted = true),
                        )
                        if (sent > 0) DirectBootStore.setBootAlertSent(context, true)
                    }
                    if (unlocked) SafetyService.send(context, SafetyService.ACTION_RESUME_SOS)
                } else if (unlocked && context.appContainer.settings.settings.first().guardianEnabled &&
                    com.sheshield.sos.ui.setup.guardianReady(context)) {
                    if (!SafetyService.send(context, SafetyService.ACTION_START_GUARDIAN)) {
                        NotificationHelper.info(context, "Guardian mode is paused", "Tap to turn shake / power-button SOS back on.")
                    }
                }
            } catch (e: Exception) {
                Log.e("BootReceiver", "boot handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
        )
    }
}
