package com.sheshield.sos.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sheshield.sos.data.settings.SettingsRepository
import com.sheshield.sos.data.settings.UserSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * UI edits update an in-memory copy instantly (smooth typing / slider drags) and
 * are written to DataStore 400 ms after the last change (debounce).
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val onTriggersChanged: () -> Unit = {},
) : ViewModel() {

    private val _settings = MutableStateFlow<UserSettings?>(null)
    /** null until DataStore has loaded, so text fields are seeded with the real values. */
    val settings: StateFlow<UserSettings?> = _settings.asStateFlow()

    private var saveJob: Job? = null
    /** Edits waiting for the debounce; replayed on the stored value so fields changed elsewhere (e.g. Guardian on Home) are never overwritten. */
    private val pendingEdits = mutableListOf<(UserSettings) -> UserSettings>()

    init {
        viewModelScope.launch { _settings.value = repository.settings.first() }
    }

    fun update(transform: (UserSettings) -> UserSettings) {
        val old = _settings.value ?: return
        val new = transform(old)
        if (new == old) return
        _settings.value = new
        pendingEdits += transform
        val before = savedBase ?: old
        if (savedBase == null) savedBase = old
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            flush()
            if (triggersChanged(before, new)) onTriggersChanged()
        }
    }

    private var savedBase: UserSettings? = null

    private suspend fun flush() {
        val edits = pendingEdits.toList()
        pendingEdits.clear()
        savedBase = null
        if (edits.isNotEmpty()) repository.update { stored -> edits.fold(stored) { acc, f -> f(acc) } }
    }

    private fun triggersChanged(a: UserSettings, b: UserSettings) =
        a.shakeEnabled != b.shakeEnabled || a.shakeSensitivity != b.shakeSensitivity || a.powerButtonEnabled != b.powerButtonEnabled

    /** Flush a pending write if the screen is closed within the debounce window. */
    override fun onCleared() {
        if (saveJob?.isActive == true && pendingEdits.isNotEmpty()) {
            val edits = pendingEdits.toList()
            pendingEdits.clear()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                repository.update { stored -> edits.fold(stored) { acc, f -> f(acc) } }
            }
        }
    }
}
