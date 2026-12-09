package com.sheshield.sos.service

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.LiveUpdatePolicy
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.PressPatternDetector
import com.sheshield.sos.core.SosState
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.core.hasLocationPermission
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.core.toMapsLink
import com.sheshield.sos.data.settings.UserSettings
import com.sheshield.sos.work.EvidenceUploadWorker
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Foreground service with two modes:
 *  - GUARDIAN: listens for shake + power-button gestures (low-priority notification)
 *  - SOS:      live-location SMS updates every N minutes + audio evidence recording
 *
 * Per-API handling:
 *  API 23-25  plain startForeground(), no channels
 *  API 26-28  startForegroundService() + notification channel
 *  API 29+    foregroundServiceType passed to startForeground (location)
 *  API 30+    + microphone type ("while-in-use" access must start from the foreground)
 *  API 34+    + specialUse type & FOREGROUND_SERVICE_* permissions in the manifest
 */
class SafetyService : LifecycleService() {

    private val container by lazy { appContainer }
    private var settings = UserSettings()

    private var shakeDetector: ShakeDetector? = null
    private var screenReceiverRegistered = false
    private val powerPattern = PressPatternDetector(requiredPresses = POWER_PRESSES, windowMillis = 3_000)

    private var trackingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var guardianMode = false
    private val siren by lazy { container.siren }
    private var guardianWakeLock: PowerManager.WakeLock? = null

    /** SYLLABUS: CoroutineExceptionHandler - a failing step must never crash the SOS service. */
    private val errorHandler = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "SOS coroutine failed", e)
        SosStateHolder.set(SosState.Error(e.message ?: "Unknown error"))
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF || intent.action == Intent.ACTION_SCREEN_ON) {
                if (powerPattern.onPress(System.currentTimeMillis())) triggerSos(TriggerSource.POWER_BUTTON)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // Must call startForeground() within ~5-10 s of startForegroundService().
        // Never replace the red SOS notification with the guardian one mid-emergency.
        goForeground(
            if (isSosActive()) NotificationHelper.sosActive(this, "SOS in progress - sharing live location")
            else NotificationHelper.guardian(this, settings.shakeEnabled, settings.powerButtonEnabled)
        )

        lifecycleScope.launch(errorHandler) {
            settings = container.settings.current()
            when (intent?.action) {
                ACTION_START_GUARDIAN -> {
                    stopGuardianListeners() // re-arm with the latest trigger settings
                    startGuardian()
                }
                ACTION_TRIGGER_SOS -> {
                    val source = intent.getStringExtra(EXTRA_SOURCE)
                        ?.let { runCatching { TriggerSource.valueOf(it) }.getOrNull() } ?: TriggerSource.BUTTON
                    if (settings.guardianEnabled) startGuardian()
                    triggerSos(source)
                }
                ACTION_CANCEL_SOS -> cancelSos()
                ACTION_STOP_SIREN -> {
                    siren.stop()
                    SosStateHolder.update { s -> if (s is SosState.Active) s.copy(sirenOn = false) else s }
                }
                ACTION_STOP -> if (isSosActive()) stopGuardianListeners() else stopEverything()
                else -> {
                    if (settings.guardianEnabled) startGuardian()
                    else if (!isSosActive()) stopEverything()
                }
            }
        }
        return START_STICKY
    }

    // ---------------------------------------------------------------- guardian

    private fun startGuardian() {
        guardianMode = true
        SosStateHolder.setGuardian(true)
        if (settings.shakeEnabled && shakeDetector == null) {
            shakeDetector = ShakeDetector(this, settings.shakeSensitivity) { triggerSos(TriggerSource.SHAKE) }
                .also { it.start() }
            // A non-wake-up accelerometer stops when the CPU sleeps (screen off).
            // Hold a partial wake lock so shake detection keeps working in a pocket.
            if (shakeDetector?.usesWakeUpSensor == false) acquireGuardianWakeLock()
        }
        if (settings.powerButtonEnabled && !screenReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
        if (!isSosActive()) {
            updateNotification(NotificationHelper.guardian(this, settings.shakeEnabled, settings.powerButtonEnabled))
        }
    }

    private fun stopGuardianListeners() {
        shakeDetector?.stop()
        shakeDetector = null
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        guardianWakeLock?.takeIf { it.isHeld }?.release()
        guardianWakeLock = null
        guardianMode = false
        SosStateHolder.setGuardian(false)
    }

    // ---------------------------------------------------------------- SOS

    private fun isSosActive() = SosStateHolder.state.value is SosState.Active

    private fun triggerSos(source: TriggerSource) {
        if (isSosActive()) return
        vibrate()
        acquireWakeLock()
        if (settings.sirenEnabled) siren.start(settings.sirenSeconds)
        val startedAt = System.currentTimeMillis()
        SosStateHolder.set(SosState.Active(source, startedAt, 0, 0, null, recording = false, sirenOn = siren.isPlaying))
        updateNotification(NotificationHelper.sosActive(this, "Getting your location and alerting contacts..."))

        lifecycleScope.launch(errorHandler) {
            settings = container.settings.current()
            val result = container.sosEngine.trigger(source)
            val link = result.location?.toMapsLink()

            var recording = false
            if (settings.recordAudio) {
                recording = container.audioRecorder.start(settings.audioSeconds) { file ->
                    file?.let { f -> lifecycleScope.launch { container.sosEngine.attachAudio(result.eventId, f.absolutePath) } }
                    SosStateHolder.update { s -> if (s is SosState.Active) s.copy(recording = false) else s }
                } != null
            }

            SosStateHolder.set(
                SosState.Active(
                    source, startedAt, result.smsSent, result.smsFailed, link, recording,
                    calledNumber = result.calledNumber, sirenOn = siren.isPlaying, alertsSent = true,
                )
            )
            if (settings.captureEvidence) captureEvidence(result.eventId)
            val text = buildString {
                append(if (result.noContacts) "No contacts saved! " else "SMS sent to ${result.smsSent} contact(s). ")
                result.calledNumber?.let { append("Calling $it. ") }
                append(link ?: "Location unavailable - turn on GPS.")
            }
            updateNotification(NotificationHelper.sosActive(this@SafetyService, text))
            startLiveTracking(result.location)
        }
    }

    /** Photos (back + front) and a short silent video, stored and queued for upload. */
    private fun captureEvidence(eventId: Long) {
        lifecycleScope.launch(errorHandler) {
            val files = container.evidenceCamera.capture(this@SafetyService, settings.videoSeconds)
            if (files.isEmpty()) return@launch
            container.history.setMedia(eventId, files.map { it.absolutePath })
            SosStateHolder.update { s -> if (s is SosState.Active) s.copy(evidenceFiles = files.size) else s }
            EvidenceUploadWorker.enqueue(this@SafetyService, eventId)
            NotificationHelper.evidenceReady(this@SafetyService, files)
        }
    }

    /**
     * Live location while SOS is active: GPS every 15 s; an SMS with the new Maps
     * link goes out whenever she has moved 100 m+ (at most once a minute), plus a
     * heartbeat every N minutes even when standing still.
     */
    private fun startLiveTracking(initial: GeoPoint?) {
        trackingJob?.cancel()
        if (!hasLocationPermission()) return
        val policy = LiveUpdatePolicy(
            minGapMillis = 60_000L,
            maxGapMillis = settings.locationUpdateMinutes * 60_000L,
            moveMeters = 100.0,
        )
        var lastSent: GeoPoint? = initial
        var lastSentAt = System.currentTimeMillis()
        trackingJob = lifecycleScope.launch(errorHandler) {
            container.location.updates(intervalMillis = 15_000L).collect { point ->
                container.settings.saveLastLocation(point)
                SosStateHolder.update { s -> if (s is SosState.Active) s.copy(lastLocationLink = point.toMapsLink()) else s }
                val now = System.currentTimeMillis()
                if (policy.shouldSend(lastSent, lastSentAt, point, now)) {
                    lastSent = point
                    lastSentAt = now
                    val report = container.sosEngine.sendLocationUpdate(point)
                    SosStateHolder.update { s -> if (s is SosState.Active) s.copy(smsSent = s.smsSent + report.sent) else s }
                    updateNotification(
                        NotificationHelper.sosActive(this@SafetyService, "Live location shared ${report.sent}x: ${point.toMapsLink()}")
                    )
                }
            }
        }
    }

    private suspend fun cancelSos() {
        val wasActive = isSosActive()
        trackingJob?.cancel()
        trackingJob = null
        container.audioRecorder.stop()
        siren.stop()
        if (wasActive) container.sosEngine.cancel(notifyContacts = true)
        SosStateHolder.set(SosState.Idle)
        releaseWakeLock()
        if (settings.guardianEnabled) startGuardian() else stopEverything()
    }

    private fun stopEverything() {
        trackingJob?.cancel()
        siren.stop()
        container.audioRecorder.stop()
        stopGuardianListeners()
        releaseWakeLock()
        if (!isSosActive()) SosStateHolder.set(SosState.Idle)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------------------------------------------------------------- helpers

    private fun foregroundTypes(): Int {
        val sdk = Build.VERSION.SDK_INT
        if (!PermissionPolicy.supportsTypedForegroundService(sdk)) return 0
        var types = 0
        if (hasLocationPermission()) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (sdk >= 30 && hasPermission(PermissionPolicy.RECORD_AUDIO)) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        if (sdk >= 30 && hasPermission(PermissionPolicy.CAMERA)) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        if (PermissionPolicy.supportsSpecialUseFgs(sdk)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        return types
    }

    private fun goForeground(notification: Notification) {
        val types = foregroundTypes()
        try {
            if (types == 0) startForeground(NotificationHelper.ID_SERVICE, notification)
            else ServiceCompat.startForeground(this, NotificationHelper.ID_SERVICE, notification, types)
        } catch (e: Exception) {
            // e.g. API 34+: microphone/location type refused when started from background.
            Log.w(TAG, "startForeground($types) refused, retrying with minimal type", e)
            val fallback = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            runCatching {
                if (fallback == 0) startForeground(NotificationHelper.ID_SERVICE, notification)
                else ServiceCompat.startForeground(this, NotificationHelper.ID_SERVICE, notification, fallback)
            }.onFailure { Log.e(TAG, "Could not enter foreground", it) }
        }
    }

    private fun updateNotification(notification: Notification) =
        NotificationHelper.notifyIfAllowed(this, NotificationHelper.ID_SERVICE, notification)

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val vibrator = ContextCompat.getSystemService(this, Vibrator::class.java) ?: return
        val pattern = longArrayOf(0, 400, 200, 400, 200, 800)
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        else vibrator.vibrate(pattern, -1)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SheShield:SOS").apply {
            setReferenceCounted(false)
            acquire(30 * 60_000L) // auto-release after 30 min as a safety net
        }
    }

    @android.annotation.SuppressLint("WakelockTimeout")
    private fun acquireGuardianWakeLock() {
        if (guardianWakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        guardianWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SheShield:Guardian").apply {
            setReferenceCounted(false)
            acquire() // released when Guardian mode is turned off
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        stopGuardianListeners()
        trackingJob?.cancel()
        siren.stop()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SafetyService"
        const val ACTION_START_GUARDIAN = "com.sheshield.sos.action.START_GUARDIAN"
        const val ACTION_TRIGGER_SOS = "com.sheshield.sos.action.SERVICE_SOS"
        const val ACTION_CANCEL_SOS = "com.sheshield.sos.action.CANCEL_SOS"
        const val ACTION_STOP = "com.sheshield.sos.action.STOP"
        const val ACTION_STOP_SIREN = "com.sheshield.sos.action.STOP_SIREN"
        const val POWER_PRESSES = 3
        const val EXTRA_SOURCE = "source"

        /**
         * Starts the service safely. On Android 12+ starting a foreground service
         * from the background throws ForegroundServiceStartNotAllowedException,
         * so we catch and report failure instead of crashing.
         */
        fun send(context: Context, action: String, source: TriggerSource? = null): Boolean = runCatching {
            val intent = Intent(context, SafetyService::class.java).setAction(action).apply {
                source?.let { putExtra(EXTRA_SOURCE, it.name) }
            }
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrElse {
            Log.w(TAG, "Could not start service for $action", it)
            false
        }
    }
}
