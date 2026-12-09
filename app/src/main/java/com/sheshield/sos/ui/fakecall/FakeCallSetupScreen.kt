package com.sheshield.sos.ui.fakecall

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sheshield.sos.ui.FakeCallActivity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FakeCallSetupScreen(onSchedule: (name: String, delaySeconds: Long) -> Unit, showMessage: (String) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("Mom") }
    var delay by rememberSaveable { mutableLongStateOf(10L) }
    val options = listOf(5L to "5 sec", 10L to "10 sec", 30L to "30 sec", 60L to "1 min", 300L to "5 min")

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Feeling unsafe or stuck in an awkward situation? Schedule a realistic incoming call " +
                "so you have a reason to leave. Lock your phone - it will ring on schedule.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(name, { name = it }, label = { Text("Caller name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Ring after")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (sec, label) ->
                FilterChip(selected = delay == sec, onClick = { delay = sec }, label = { Text(label) })
            }
        }
        Button(onClick = {
            onSchedule(name, delay)
            showMessage("Fake call from $name in ${options.first { it.first == delay }.second}")
        }, modifier = Modifier.fillMaxWidth()) { Text("Schedule fake call") }
        OutlinedButton(onClick = {
            context.startActivity(Intent(context, FakeCallActivity::class.java).putExtra(FakeCallActivity.EXTRA_CALLER, name))
        }, modifier = Modifier.fillMaxWidth()) { Text("Ring now") }
    }
}
