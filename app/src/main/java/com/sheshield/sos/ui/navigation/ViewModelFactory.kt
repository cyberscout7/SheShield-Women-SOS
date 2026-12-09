package com.sheshield.sos.ui.navigation

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sheshield.sos.di.AppContainer
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.service.SosStateHolder
import com.sheshield.sos.ui.contacts.ContactsViewModel
import com.sheshield.sos.ui.history.HistoryViewModel
import com.sheshield.sos.ui.settings.SettingsViewModel

/** Constructor injection for ViewModels without a DI framework. */
fun appViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer { ContactsViewModel(container.contacts) { container.phoneBook.load() } }
    initializer { HistoryViewModel(container.history, container.contacts.contacts) }
    initializer {
        SettingsViewModel(container.settings) {
            // Re-arm Guardian mode so new shake / power settings apply immediately.
            if (SosStateHolder.guardianRunning.value) SafetyService.send(container.app, SafetyService.ACTION_START_GUARDIAN)
        }
    }
}
