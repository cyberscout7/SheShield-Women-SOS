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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.CallTargetResolver
import com.sheshield.sos.core.DirectBootStore
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.SosMessageBuilder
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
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
    private var callJob: Job? = null
    private var audioJob: Job? = null
    @Volatile private var contactNumbers: List<String> = emptyList()
    @Volatile private var lastPoint: GeoPoint? = null
    private var currentEventId: Long? = null
    private var inForeground = false

    /** SYLLABUS: CoroutineExceptionHandler - a failing step must never crash the SOS service. */
    private val errorHandler = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "SOS step failed", e)
        // One failing step (camera, network...) must not end an active SOS.
        if (!isSosActive()) SosStateHolder.set(SosState.Error(e.message ?: "Unknown error"))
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
        // First start came via startForegroundService(): enter the foreground now (5 s limit).
        // Later commands arrive via plain startService() (see send()), so no re-entry is needed,
        // except while the app is visible, where newly granted types (camera/mic) are added.
        val notification = if (isSosActive()) NotificationHelper.sosActive(this, "SOS in progress - sharing live location")
        else NotificationHelper.guardian(this, settings.shakeEnabled, settings.powerButtonEnabled)
        if (!inForeground || appVisible) {
            goForeground(notification)
            inForeground = true
            running = true
        } else {
            updateNotification(notification)
        }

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
                ACTION_RESUME_SOS -> {
                    if (settings.guardianEnabled) startGuardian()
                    resumeSos()
                }
                ACTION_POWER_MENU -> onPowerMenu()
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
        acquireWakeLock()
        // Immediate, local feedback first: siren + continuous vibration (or one burst if siren is off).
        if (settings.sirenEnabled) siren.start(settings.sirenSeconds) else vibrate()
        val startedAt = System.currentTimeMillis()
        SosStateHolder.set(SosState.Active(source, startedAt, 0, 0, null, recording = false, sirenOn = siren.isPlaying))
        updateNotification(NotificationHelper.sosActive(this, "Alerting your contacts..."))
        // App on screen: refresh FGS types so camera/mic granted since Guardian started are usable.
        // (From the background we keep the types we already have - re-calling could only lose some.)
        if (appVisible) goForeground(NotificationHelper.sosActive(this, "Alerting your contacts..."))
        registerShutdownReceiver()

        val eventId = CompletableDeferred<Long>()
        // Evidence starts at once, in parallel with SMS/location. Camera clips carry sound;
        // the separate audio recording follows once the camera is done (one mic user at a time).
        if (settings.captureEvidence) {
            captureEvidence(eventId, then = { if (settings.recordAudio) startAudioEvidence(eventId) })
        } else if (settings.recordAudio) {
            startAudioEvidence(eventId)
        }

        lifecycleScope.launch(errorHandler) {
            settings = container.settings.current()
            val numbers = container.contacts.all().map { it.phone }
            contactNumbers = numbers
            DirectBootStore.markActive(this@SafetyService, numbers, settings.userName, source.name)

            // SMS to ALL contacts (offline-capable); calls are handled by the call chain below.
            val result = container.sosEngine.trigger(source, placeCall = false)
            eventId.complete(result.eventId)
            currentEventId = result.eventId
            result.location?.let { lastPoint = it; DirectBootStore.updateLocation(this@SafetyService, it) }
            val link = result.location?.toMapsLink()

            SosStateHolder.update { s ->
                if (s is SosState.Active) s.copy(smsSent = result.smsSent, smsFailed = result.smsFailed, lastLocationLink = link, alertsSent = true) else s
            }
            val text = buildString {
                append(if (result.noContacts) "No contacts saved! " else "SMS sent to ${result.smsSent} contact(s). ")
                append(link ?: "Location unavailable - turn on GPS.")
            }
            updateNotification(NotificationHelper.sosActive(this@SafetyService, text))
            startLiveTracking(result.location)
            startCallChain(numbers)
        }
    }

    /** Calls every contact in turn (or only primary / 112, per Settings). */
    private fun startCallChain(numbers: List<String>) {
        if (!settings.autoCall112) return
        val targets = CallTargetResolver.resolveAll(settings.callTarget, numbers, settings.emergencyNumber)
        callJob?.cancel()
        callJob = lifecycleScope.launch(errorHandler) {
            container.callChain.run(targets, settings.simChoice) { number ->
                SosStateHolder.update { s -> if (s is SosState.Active) s.copy(calledNumber = number) else s }
                currentEventId?.let { id -> lifecycleScope.launch { container.sosEngine.markCalled(id) } }
            }
        }
    }

    /**
     * Audio evidence. If the microphone is busy (e.g. the SOS call grabbed it) the
     * start is retried every 5 s for up to a minute.
     */
    private fun startAudioEvidence(eventId: CompletableDeferred<Long>) {
        audioJob?.cancel()
        audioJob = lifecycleScope.launch(errorHandler) {
            repeat(12) {
                val file = container.audioRecorder.start(settings.audioSeconds) { done ->
                    lifecycleScope.launch {
                        done?.let { container.sosEngine.attachAudio(eventId.await(), it.absolutePath) }
                        siren.setGapped(false) // evidence done -> siren back to non-stop
                        SosStateHolder.update { s -> if (s is SosState.Active) s.copy(recording = false) else s }
                    }
                }
                if (file != null) {
                    siren.setGapped(true)
                    SosStateHolder.update { s -> if (s is SosState.Active) s.copy(recording = true) else s }
                    return@launch
                }
                delay(5_000)
            }
        }
    }

    /**
     * Photos + video clips from BACK and FRONT cameras, with sound and GPS embedded.
     * The siren switches to "gapped" mode meanwhile so the audio has clean voice windows.
     */
    private fun captureEvidence(eventId: CompletableDeferred<Long>, then: () -> Unit) {
        lifecycleScope.launch(errorHandler) {
            siren.setGapped(true)
            // Wait briefly for the first GPS fix so it can be stamped into the media.
            val loc = (lastPoint ?: withTimeoutOrNull(6_000) { eventId.await(); lastPoint })?.let { p ->
                android.location.Location("sheshield").apply { latitude = p.latitude; longitude = p.longitude; time = System.currentTimeMillis() }
            }
            val files = try {
                container.evidenceCamera.capture(this@SafetyService, settings.videoSeconds, withAudio = settings.recordAudio, location = loc) { _ ->
                    SosStateHolder.update { s -> if (s is SosState.Active) s.copy(evidenceFiles = s.evidenceFiles + 1) else s }
                }
            } finally {
                if (!settings.recordAudio) siren.setGapped(false)
                then()
            }
            if (files.isEmpty()) return@launch
            val id = eventId.await()
            container.history.setMedia(id, files.map { it.absolutePath })
            EvidenceUploadWorker.enqueue(this@SafetyService, id)
            val contacts = container.contacts.all().map { it.name to it.phone }
            val text = "SOS evidence from ${settings.userName.ifBlank { "me" }}. I need help! Location: ${lastPoint?.toMapsLink() ?: "unknown"}"
            NotificationHelper.evidenceReady(this@SafetyService, files, contacts, text)
        }
    }

    /** Phone restarted during an SOS: resume live tracking (contacts were already told by BootReceiver). */
    private fun resumeSos() {
        val snap = DirectBootStore.read(this)
        if (!snap.active) { if (!settings.guardianEnabled) stopEverything(); return }
        if (isSosActive()) return
        acquireWakeLock()
        contactNumbers = snap.numbers
        lastPoint = snap.lastPoint
        val source = runCatching { TriggerSource.valueOf(snap.source) }.getOrDefault(TriggerSource.BUTTON)
        SosStateHolder.set(SosState.Active(source, System.currentTimeMillis(), 0, 0, snap.lastPoint?.toMapsLink(), recording = false, alertsSent = true))
        updateNotification(NotificationHelper.sosActive(this, "SOS resumed after restart - sharing live location"))
        registerShutdownReceiver()
        lifecycleScope.launch(errorHandler) {
            currentEventId = container.history.latestOpen()?.id
            startLiveTracking(initial = null) // first update goes out as soon as GPS has a fix
        }
    }

    // ---------------------------------------------------------------- power-off protection

    /** ACTION_SHUTDOWN: the phone is switching off. We get ~1-2 s: fire the SMS synchronously. */
    private val shutdownReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isSosActive()) return
            container.sms.sendImmediately(
                contactNumbers, SosMessageBuilder.powerOffMessage(settings.userName, lastPoint, restarted = false),
            )
            DirectBootStore.setBootAlertSent(context, false) // still warn again after the restart
        }
    }
    private var shutdownReceiverRegistered = false

    private fun registerShutdownReceiver() {
        if (shutdownReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SHUTDOWN)
            addAction("android.intent.action.QUICKBOOT_POWEROFF") // some OEMs (HTC, older Xiaomi)
        }
        ContextCompat.registerReceiver(this, shutdownReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        shutdownReceiverRegistered = true
    }

    private fun unregisterShutdownReceiver() {
        if (!shutdownReceiverRegistered) return
        runCatching { unregisterReceiver(shutdownReceiver) }
        shutdownReceiverRegistered = false
    }

    /** Accessibility service saw the power menu open during SOS. */
    private fun onPowerMenu() {
        if (!isSosActive()) return
        lifecycleScope.launch(errorHandler) {
            container.sms.sendToAll(contactNumbers, SosMessageBuilder.powerMenuMessage(settings.userName, lastPoint))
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
        var lastSentAt = if (initial == null) 0L else System.currentTimeMillis()
        trackingJob = lifecycleScope.launch(errorHandler) {
            container.location.updates(intervalMillis = 15_000L).collect { point ->
                lastPoint = point
                DirectBootStore.updateLocation(this@SafetyService, point)
                container.settings.saveLastLocation(point)
                SosStateHolder.update { s -> if (s is SosState.Active) s.copy(lastLocationLink = point.toMapsLink()) else s }
                val now = System.currentTimeMillis()
                if (policy.shouldSend(lastSent, lastSentAt, point, now)) {
                    lastSent = point
                    lastSentAt = now
                    val report = container.sosEngine.sendLocationUpdate(point, contactNumbers)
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
        trackingJob?.cancel(); trackingJob = null
        callJob?.cancel(); callJob = null
        audioJob?.cancel(); audioJob = null
        // Keep the partial recording: stop() returns the file, attach it to the event.
        container.audioRecorder.stop()?.let { f -> currentEventId?.let { container.sosEngine.attachAudio(it, f.absolutePath) } }
        siren.stop()
        unregisterShutdownReceiver()
        DirectBootStore.clear(this)
        if (wasActive) container.sosEngine.cancel(notifyContacts = true, numbers = contactNumbers)
        currentEventId = null
        SosStateHolder.set(SosState.Idle)
        releaseWakeLock()
        if (settings.guardianEnabled) startGuardian() else stopEverything()
    }

    private fun stopEverything() {
        running = false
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

    /**
     * Enters the foreground with as many service types as Android allows right now.
     * Android 14+ refuses camera/mic (and location without background permission) when
     * started from the background (e.g. after boot), so we step down instead of crashing.
     */
    private fun goForeground(notification: Notification) {
        val full = foregroundTypes()
        val candidates = buildList {
            add(full)
            if (Build.VERSION.SDK_INT >= 29) add(full and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION.or(specialUseType()))
            add(specialUseType())
        }.distinct()
        for (types in candidates) {
            val ok = runCatching {
                if (types == 0) startForeground(NotificationHelper.ID_SERVICE, notification)
                else ServiceCompat.startForeground(this, NotificationHelper.ID_SERVICE, notification, types)
            }.onFailure { Log.w(TAG, "startForeground($types) refused", it) }.isSuccess
            if (ok) return
        }
        Log.e(TAG, "Could not enter foreground")
    }

    private fun specialUseType() = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

    private val appVisible: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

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
        running = false
        inForeground = false
        stopGuardianListeners()
        trackingJob?.cancel()
        callJob?.cancel()
        siren.stop()
        unregisterShutdownReceiver()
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
        const val ACTION_RESUME_SOS = "com.sheshield.sos.action.RESUME_SOS"
        const val ACTION_POWER_MENU = "com.sheshield.sos.action.POWER_MENU"
        const val POWER_PRESSES = 3
        const val EXTRA_SOURCE = "source"

        @Volatile var running = false
            private set

        /**
         * Starts the service safely. On Android 12+ starting a foreground service
         * from the background throws ForegroundServiceStartNotAllowedException,
         * so we catch and report failure instead of crashing.
         */
        fun send(context: Context, action: String, source: TriggerSource? = null): Boolean = runCatching {
            val intent = Intent(context, SafetyService::class.java).setAction(action).apply {
                source?.let { putExtra(EXTRA_SOURCE, it.name) }
            }
            // Already running in the foreground -> plain startService (no new 5 s startForeground deadline).
            if (running) context.startService(intent) else ContextCompat.startForegroundService(context, intent)
            true
        }.getOrElse {
            Log.w(TAG, "Could not start service for $action", it)
            false
        }
    }
}
