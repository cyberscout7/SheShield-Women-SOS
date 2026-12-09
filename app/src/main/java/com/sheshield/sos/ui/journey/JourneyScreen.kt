package com.sheshield.sos.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.ui.home.SosViewModel
import com.sheshield.sos.ui.theme.SafeGreen
import java.text.DateFormat
import java.util.Date

/** "Safe journey" check-in timer, inspired by T-Safe's travel monitoring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyScreen(viewModel: SosViewModel) {
    val journey by viewModel.journey.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableIntStateOf(30) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (journey.active) {
            Text("Journey in progress", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Destination: ${journey.destination.ifBlank { "-" }}")
            Text("Check in before: ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(journey.deadlineMillis))}")
            Text("If you don't check in, your contacts automatically get an SOS SMS with your last known location.",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = { viewModel.endJourney() }, colors = ButtonDefaults.buttonColors(containerColor = SafeGreen),
                modifier = Modifier.fillMaxWidth()) { Text("I reached safely") }
            OutlinedButton(onClick = { viewModel.extendJourney(15) }, modifier = Modifier.fillMaxWidth()) { Text("Need 15 more minutes") }
        } else {
            Text("Travelling alone in a cab or at night? Set an expected arrival time. " +
                "If you don't check in by then, SheShield alerts your contacts.")
            OutlinedTextField(destination, { destination = it }, label = { Text("Where are you going?") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Expected travel time")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m m") })
                }
            }
            Button(onClick = { viewModel.startJourney(destination, minutes) }, modifier = Modifier.fillMaxWidth()) {
                Text("Start safe journey")
            }
        }
    }
}
