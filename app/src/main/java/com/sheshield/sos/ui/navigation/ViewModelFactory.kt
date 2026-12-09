package com.sheshield.sos.ui.navigation

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sheshield.sos.di.AppContainer
import com.sheshield.sos.ui.contacts.ContactsViewModel
import com.sheshield.sos.ui.history.HistoryViewModel
import com.sheshield.sos.ui.settings.SettingsViewModel

/** Constructor injection for ViewModels without a DI framework. */
fun appViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer { ContactsViewModel(container.contacts) }
    initializer { HistoryViewModel(container.history) }
    initializer { SettingsViewModel(container.settings) }
}
