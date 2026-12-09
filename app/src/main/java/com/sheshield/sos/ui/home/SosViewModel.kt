package com.sheshield.sos.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.Outcome
import com.sheshield.sos.core.SosState
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.data.settings.JourneyState
import com.sheshield.sos.data.settings.UserSettings
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.service.SosStateHolder
import com.sheshield.sos.work.FakeCallWorker
import com.sheshield.sos.work.SafeJourneyWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * SYLLABUS: MVVM ViewModel exposing StateFlow to Compose.
 * Activity-scoped so the volume-key handler in MainActivity and the Home
 * screen share the same countdown.
 */
class SosViewModel(app: Application) : AndroidViewModel(app) {

    private val container = app.appContainer
    private val countdown = MutableStateFlow<SosState.Countdown?>(null)
    private var countdownJob: Job? = null

    /** Local countdown overrides the service state while it is running. */
    val sosState: StateFlow<SosState> = combine(countdown, SosStateHolder.state) { c, s -> c ?: s }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SosState.Idle)

    val settings: StateFlow<UserSettings> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    /** false until DataStore has really loaded, so the welcome dialog never flashes. */
    val onboardingNeeded: StateFlow<Boolean> = container.settings.settings.map { !it.onboardingDone }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val contactCount: StateFlow<Int> = container.contacts.contacts.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val guardianRunning: StateFlow<Boolean> = SosStateHolder.guardianRunning

    val lastLocation: StateFlow<GeoPoint?> = container.settings.lastLocation
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val journey: StateFlow<JourneyState> = container.settings.journey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SafeJourneyWorker.inactive())

    private val _address = MutableStateFlow<String?>(null)
    val address: StateFlow<String?> = _address.asStateFlow()

    private val _locating = MutableStateFlow(false)
    val locating: StateFlow<Boolean> = _locating.asStateFlow()

    // ------------------------------------------------------------------ SOS

    fun startCountdown(source: TriggerSource) {
        if (countdownJob?.isActive == true || SosStateHolder.state.value is SosState.Active) return
        countdownJob = viewModelScope.launch {
            val seconds = settings.value.countdownSeconds
            for (s in seconds downTo 1) {
                countdown.value = SosState.Countdown(s, source)
                delay(1_000)
            }
            countdown.value = null
            fireSos(source)
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdown.value = null
    }

    fun sendNow() {
        val source = countdown.value?.source ?: TriggerSource.BUTTON
        cancelCountdown()
        fireSos(source)
    }

    private fun fireSos(source: TriggerSource) {
        val ctx = getApplication<Application>()
        val started = SafetyService.send(ctx, SafetyService.ACTION_TRIGGER_SOS, source)
        if (!started) {
            // Fallback: the service could not start -> still send SMS / call directly.
            viewModelScope.launch { container.sosEngine.trigger(source) }
        }
    }

    fun stopSiren() {
        SafetyService.send(getApplication(), SafetyService.ACTION_STOP_SIREN)
    }

    fun imSafe() {
        SafetyService.send(getApplication(), SafetyService.ACTION_CANCEL_SOS)
    }

    // ------------------------------------------------------------------ Guardian

    fun setGuardian(enabled: Boolean) = viewModelScope.launch {
        container.settings.update { it.copy(guardianEnabled = enabled) }
        val ctx = getApplication<Application>()
        if (enabled) SafetyService.send(ctx, SafetyService.ACTION_START_GUARDIAN)
        else if (SosStateHolder.state.value !is SosState.Active) SafetyService.send(ctx, SafetyService.ACTION_STOP)
    }

    /** Called on app start: re-arm guardian mode if the user left it on. */
    fun restoreGuardian() = viewModelScope.launch {
        val s = container.settings.current()
        val app = getApplication<Application>()
        if (s.guardianEnabled && !SosStateHolder.guardianRunning.value &&
            com.sheshield.sos.ui.setup.guardianReady(app)) {
            SafetyService.send(getApplication(), SafetyService.ACTION_START_GUARDIAN)
        }
    }

    // ------------------------------------------------------------------ Location

    private var lastRefreshAt = 0L

    /** @param force false = skip if refreshed in the last minute (tab switches don't restart GPS). */
    fun refreshLocation(force: Boolean = true) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        if (_locating.value || (!force && now - lastRefreshAt < 60_000)) return@launch
        lastRefreshAt = now
        _locating.value = true
        val point = container.location.currentLocation()
        if (point != null) {
            container.settings.saveLastLocation(point)
            _address.value = when (val a = container.remote.addressFor(point)) {
                is Outcome.Success -> a.value
                is Outcome.Failure -> null // offline: the map link is still shown
            }
        }
        _locating.value = false
    }

    // ------------------------------------------------------------------ Fake call & journey

    fun scheduleFakeCall(name: String, delaySeconds: Long) =
        FakeCallWorker.schedule(getApplication(), name.ifBlank { "Mom" }, delaySeconds)

    fun startJourney(destination: String, minutes: Int) = viewModelScope.launch {
        val deadline = System.currentTimeMillis() + minutes * 60_000L
        container.settings.setJourney(JourneyState(true, destination, deadline))
        SafeJourneyWorker.schedule(getApplication(), deadline)
    }

    fun endJourney() = viewModelScope.launch {
        SafeJourneyWorker.cancel(getApplication())
        container.settings.setJourney(SafeJourneyWorker.inactive())
    }

    fun extendJourney(minutes: Int) = viewModelScope.launch {
        val j = journey.value
        if (!j.active) return@launch
        val deadline = maxOf(j.deadlineMillis, System.currentTimeMillis()) + minutes * 60_000L
        container.settings.setJourney(j.copy(deadlineMillis = deadline))
        SafeJourneyWorker.schedule(getApplication(), deadline)
    }

    /** One-screen setup: name + first trusted contact. */
    /** Debug/demo only (CI screenshots). */
    fun addDemoContact(name: String, phone: String) = viewModelScope.launch {
        runCatching { container.contacts.add(name, phone, "") }
    }

    fun completeOnboarding(name: String, contactName: String, contactPhone: String) = viewModelScope.launch {
        if (contactPhone.isNotBlank()) container.contacts.add(contactName.ifBlank { "Emergency contact" }, contactPhone, "")
        container.settings.update { it.copy(userName = name.trim(), onboardingDone = true) }
    }
}
