package com.sheshield.sos.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.sheshield.sos.core.PressPatternDetector
import com.sheshield.sos.core.SosState
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.ui.setup.guardianReady
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Accessibility service that makes "Volume-down x4" work when the app is CLOSED,
 * in the background and even with the screen off (Android delivers hardware keys to
 * accessibility services before apps). It never blocks the key: volume still changes.
 *
 * During an active SOS it also watches for the power menu (switch-off dialog) and
 * alerts contacts that someone may be turning the phone off.
 *
 * The user must turn it on once: Settings > Accessibility > SheShield SOS.
 */
class VolumeKeyService : AccessibilityService() {

    private val pattern = PressPatternDetector(requiredPresses = VOLUME_PRESSES, windowMillis = 3_000)
    private var lastPowerMenuAlert = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastGuardianCheck = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        ensureGuardian(force = true)
    }

    /**
     * Android keeps an enabled accessibility service alive (and re-binds it after the
     * process is killed, e.g. by ColorOS / MIUI cleaners). We use that to revive the
     * Guardian service, so shake + power SOS keeps working with the app closed and the
     * screen locked. Bound accessibility services may start foreground services from
     * the background.
     */
    private fun ensureGuardian(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastGuardianCheck < 60_000) return
        lastGuardianCheck = now
        if (SosStateHolder.guardianRunning.value || SosStateHolder.state.value is SosState.Active) return
        scope.launch {
            runCatching {
                val settings = withContext(Dispatchers.IO) { appContainer.settings.current() }
                if (settings.guardianEnabled && withContext(Dispatchers.IO) { guardianReady(this@VolumeKeyService) }) {
                    SafetyService.send(this@VolumeKeyService, SafetyService.ACTION_START_GUARDIAN)
                }
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        ensureGuardian()
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (pattern.onPress(System.currentTimeMillis()) && SosStateHolder.state.value !is SosState.Active) {
                // Accessibility services may start foreground services from the background.
                SafetyService.send(this, SafetyService.ACTION_TRIGGER_SOS, TriggerSource.VOLUME_KEY)
            }
        }
        return false // don't swallow the key
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        ensureGuardian()
        if (SosStateHolder.state.value !is SosState.Active) return
        val cls = event.className?.toString().orEmpty().lowercase()
        val looksLikePowerMenu = POWER_MENU_HINTS.any { cls.contains(it) }
        val now = System.currentTimeMillis()
        if (looksLikePowerMenu && now - lastPowerMenuAlert > 60_000) {
            lastPowerMenuAlert = now
            SafetyService.send(this, SafetyService.ACTION_POWER_MENU)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val VOLUME_PRESSES = 4
        @Volatile var running = false
            private set

        /** AOSP "GlobalActions", OEM power dialogs (ColorOS, MIUI, One UI ...). */
        private val POWER_MENU_HINTS = listOf("globalactions", "shutdown", "poweroff", "powermenu", "power_menu", "reboot")

        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, VolumeKeyService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
