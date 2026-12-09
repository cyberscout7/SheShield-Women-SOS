package com.sheshield.sos.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sheshield.sos.appContainer
import com.sheshield.sos.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Android 14+ forbids starting location/microphone foreground services from
 * BOOT_COMPLETED, so after a reboot we only remind the user to re-open the app.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (context.appContainer.settings.settings.first().guardianEnabled) {
                    NotificationHelper.info(context, "Guardian mode is paused", "Tap to turn shake / power-button SOS back on.")
                }
            } finally {
                pending.finish()
            }
        }
    }
}
