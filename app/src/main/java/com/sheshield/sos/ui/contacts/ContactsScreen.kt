package com.sheshield.sos.ui.contacts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.core.PhoneBookDedup
import com.sheshield.sos.core.PhoneBookEntry
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.core.isValidPhone
import com.sheshield.sos.data.PhoneBookReader
import com.sheshield.sos.data.local.ContactEntity
import com.sheshield.sos.ui.theme.WarnAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(viewModel: ContactsViewModel, showMessage: (String) -> Unit) {
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var prefillName by rememberSaveable { mutableStateOf("") }
    var prefillPhone by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let { showMessage(it); viewModel.messageShown() }
    }

    // In-app phone-book picker: duplicates from Google / SIM / WhatsApp accounts are
    // merged, and READ_CONTACTS is asked only when the user taps "From phone".
    val phoneBook by viewModel.phoneBook.collectAsStateWithLifecycle()
    val loadingBook by viewModel.loadingPhoneBook.collectAsStateWithLifecycle()
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.openPhoneBook() else showMessage("Allow contacts access to pick from your phone book")
    }
    val openPicker: () -> Unit = {
        if (context.hasPermission(PhoneBookReader.PERMISSION)) viewModel.openPhoneBook()
        else contactsPermission.launch(PhoneBookReader.PERMISSION)
    }

    Box(Modifier.fillMaxSize()) {
        if (contacts.isEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.primary)
                Text("No emergency contacts yet", style = MaterialTheme.typography.titleMedium)
                Text("Add family or friends who should get your SOS SMS and live location.")
            }
        }
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
            items(contacts, key = { it.id }) { contact ->
                ContactRow(contact, onDelete = { viewModel.delete(contact) }, onPrimary = { viewModel.makePrimary(contact) })
            }
        }
        Row(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExtendedFloatingActionButton(
                onClick = openPicker,
                icon = { Icon(Icons.Filled.Person, null) },
                text = { Text("From phone") },
            )
            ExtendedFloatingActionButton(
                onClick = { prefillName = ""; prefillPhone = ""; showDialog = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Add") },
            )
        }
    }

    phoneBook?.let { book ->
        PhoneBookDialog(
            entries = book,
            loading = loadingBook,
            savedPhones = contacts.map { it.phone }.toSet(),
            onPick = { viewModel.addFromPhoneBook(it) },
            onDismiss = viewModel::closePhoneBook,
        )
    }

    if (showDialog) {
        AddContactDialog(
            initialName = prefillName,
            initialPhone = prefillPhone,
            onDismiss = { showDialog = false },
            onSave = { n, p, r -> viewModel.add(n, p, r) { ok -> if (ok) showDialog = false } },
        )
    }
}

@Composable
private fun ContactRow(contact: ContactEntity, onDelete: () -> Unit, onPrimary: () -> Unit) {
    ListItem(
        headlineContent = { Text(contact.name) },
        supportingContent = { Text(listOf(contact.phone, contact.relation).filter { it.isNotBlank() }.joinToString(" · ")) },
        leadingContent = {
            IconButton(onClick = onPrimary) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = if (contact.isPrimary) "Primary contact" else "Make primary",
                    tint = if (contact.isPrimary) WarnAmber else MaterialTheme.colorScheme.outline,
                )
            }
        },
        trailingContent = { IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") } },
    )
}

@Composable
private fun AddContactDialog(
    initialName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var relation by remember { mutableStateOf("") }
    val phoneError = phone.isNotBlank() && !phone.isValidPhone()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Emergency contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    phone, { phone = it },
                    label = { Text("Mobile number") },
                    isError = phoneError,
                    supportingText = { if (phoneError) Text("10-digit Indian mobile or +countrycode number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(relation, { relation = it }, label = { Text("Relation (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, phone, relation) }, enabled = name.isNotBlank() && !phoneError && phone.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PhoneBookDialog(
    entries: List<PhoneBookEntry>,
    loading: Boolean,
    savedPhones: Set<String>,
    onPick: (PhoneBookEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(entries, query) { PhoneBookDedup.search(entries, query) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick from phone book") },
        text = {
            Column {
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text("Search name or number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else if (filtered.isEmpty()) {
                    Text("No contacts found", Modifier.padding(16.dp))
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(filtered, key = { it.phone }) { entry ->
                        val saved = entry.phone in savedPhones
                        ListItem(
                            headlineContent = { Text(entry.name) },
                            supportingContent = { Text(entry.phone) },
                            trailingContent = {
                                if (saved) Icon(Icons.Filled.Check, "Already added", tint = MaterialTheme.colorScheme.primary)
                                else TextButton(onClick = { onPick(entry) }) { Text("Add") }
                            },
                            modifier = Modifier.clickable(enabled = !saved) { onPick(entry) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
