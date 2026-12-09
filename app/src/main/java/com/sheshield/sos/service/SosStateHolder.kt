package com.sheshield.sos.service

import com.sheshield.sos.core.SosState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide single source of truth shared by the service (writer) and
 * ViewModels (readers). SYLLABUS: StateFlow + visibility modifiers (internal setters).
 */
object SosStateHolder {
    private val _state = MutableStateFlow<SosState>(SosState.Idle)
    val state: StateFlow<SosState> = _state.asStateFlow()

    private val _guardianRunning = MutableStateFlow(false)
    val guardianRunning: StateFlow<Boolean> = _guardianRunning.asStateFlow()

    internal fun set(state: SosState) { _state.value = state }
    internal fun update(transform: (SosState) -> SosState) { _state.value = transform(_state.value) }
    internal fun setGuardian(running: Boolean) { _guardianRunning.value = running }
}
