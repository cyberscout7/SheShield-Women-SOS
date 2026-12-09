package com.sheshield.sos.core

/**
 * SYLLABUS: Enum class. Where an SOS came from (shown in history + server payload).
 */
enum class TriggerSource(val label: String) {
    BUTTON("SOS button"),
    SHAKE("Phone shake"),
    POWER_BUTTON("Power button x3"),
    VOLUME_KEY("Volume-down x4"),
    WIDGET("Home-screen widget"),
    SHORTCUT("Launcher shortcut"),
    SAFE_JOURNEY("Missed safe-journey check-in"),
}

/**
 * SYLLABUS: Sealed class modelling every UI state of the SOS feature.
 * The Home screen renders one branch at a time with an exhaustive `when`.
 */
sealed interface SosState {
    data object Idle : SosState
    data class Countdown(val secondsLeft: Int, val source: TriggerSource) : SosState
    data class Active(
        val source: TriggerSource,
        val startedAt: Long,
        val smsSent: Int,
        val smsFailed: Int,
        val lastLocationLink: String?,
        val recording: Boolean,
        val calledNumber: String? = null,
        val sirenOn: Boolean = false,
        val evidenceFiles: Int = 0,
        val alertsSent: Boolean = false,
    ) : SosState
    data class Error(val message: String) : SosState
}
