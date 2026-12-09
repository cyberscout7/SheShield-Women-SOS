package com.sheshield.sos.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sheshield.sos.core.Outcome
import com.sheshield.sos.core.PhoneBookEntry
import com.sheshield.sos.data.local.ContactEntity
import com.sheshield.sos.data.repository.ContactRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Depends only on the [ContactRepository] interface -> unit-tested with a fake. */
class ContactsViewModel(
    private val repository: ContactRepository,
    private val phoneBookLoader: suspend () -> List<PhoneBookEntry> = { emptyList() },
) : ViewModel() {

    /** null = picker closed; empty list while loading. */
    private val _phoneBook = MutableStateFlow<List<PhoneBookEntry>?>(null)
    val phoneBook: StateFlow<List<PhoneBookEntry>?> = _phoneBook.asStateFlow()

    private val _loadingPhoneBook = MutableStateFlow(false)
    val loadingPhoneBook: StateFlow<Boolean> = _loadingPhoneBook.asStateFlow()

    fun openPhoneBook() = viewModelScope.launch {
        _phoneBook.value = emptyList()
        _loadingPhoneBook.value = true
        _phoneBook.value = phoneBookLoader()
        _loadingPhoneBook.value = false
    }

    fun closePhoneBook() { _phoneBook.value = null }

    fun addFromPhoneBook(entry: PhoneBookEntry) = add(entry.name, entry.phone, "")


    val contacts: StateFlow<List<ContactEntity>> = repository.contacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** @return true if saved (so the dialog can close). */
    fun add(name: String, phone: String, relation: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val result = repository.add(name, phone, relation)) {
                is Outcome.Success -> { _message.value = "$name added"; onDone(true) }
                is Outcome.Failure -> { _message.value = result.reason; onDone(false) }
            }
        }
    }

    fun delete(contact: ContactEntity) = viewModelScope.launch {
        repository.delete(contact)
        _message.value = "${contact.name} removed"
    }

    fun makePrimary(contact: ContactEntity) = viewModelScope.launch { repository.makePrimary(contact) }

    fun messageShown() { _message.value = null }
}
