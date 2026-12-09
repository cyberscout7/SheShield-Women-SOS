package com.sheshield.sos.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sheshield.sos.data.local.SosEventEntity
import com.sheshield.sos.data.repository.HistoryRepository
import com.sheshield.sos.sos.EvidenceShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Event + which evidence files still exist. File checks run on IO, never during composition. */
data class HistoryItem(val event: SosEventEntity, val evidence: List<File>, val audio: File?)

class HistoryViewModel(
    private val repository: HistoryRepository,
    contacts: kotlinx.coroutines.flow.Flow<List<com.sheshield.sos.data.local.ContactEntity>> = kotlinx.coroutines.flow.flowOf(emptyList()),
) : ViewModel() {
    val contacts: StateFlow<List<com.sheshield.sos.data.local.ContactEntity>> =
        contacts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<HistoryItem>> = repository.events
        .map { events ->
            events.map { e ->
                HistoryItem(
                    event = e,
                    evidence = EvidenceShare.files(e.mediaPaths),
                    audio = e.audioPath?.let(::File)?.takeIf { it.exists() },
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clear() = viewModelScope.launch { repository.clear() }
}
