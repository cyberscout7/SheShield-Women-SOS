@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sheshield.sos.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.BuildConfig
import com.sheshield.sos.core.CallTarget
import com.sheshield.sos.core.hasLocationPermission
import com.sheshield.sos.core.hasPermission
import androidx.compose.runtime.remember
import com.sheshield.sos.service.SafetyService
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val loaded by viewModel.settings.collectAsStateWithLifecycle()
    val s = loaded ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Section("Profile")
        SettingField(s.userName, "Your name (shown in SOS SMS)") { v -> viewModel.update { it.copy(userName = v) } }
        SettingField(s.messageTemplate, "SOS message", singleLine = false) { v -> viewModel.update { it.copy(messageTemplate = v) } }

        Section("SOS behaviour")
        SliderRow("Countdown before sending", s.countdownSeconds, 0..10, "s") { v -> viewModel.update { it.copy(countdownSeconds = v) } }
        SwitchRow("Auto-call during SOS", s.autoCall112) { v -> viewModel.update { it.copy(autoCall112 = v) } }
        Text("Who to call", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CallTarget.entries.forEach { target ->
                FilterChip(
                    selected = s.callTarget == target,
                    onClick = { viewModel.update { it.copy(callTarget = target) } },
                    label = {
                        Text(
                            when (target) {
                                CallTarget.ALL_CONTACTS -> "All, one by one"
                                CallTarget.PRIMARY_CONTACT -> "Primary only"
                                CallTarget.EMERGENCY_NUMBER -> "112"
                            }
                        )
                    },
                )
            }
        }
        SettingField(s.emergencyNumber, "Emergency number", keyboardType = KeyboardType.Phone) { v ->
            viewModel.update { it.copy(emergencyNumber = v.filter(Char::isDigit).take(12).ifEmpty { "112" }) }
        }
        Text("SIM for SOS calls and SMS (dual-SIM phones)", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Auto", 1 to "SIM 1", 2 to "SIM 2").forEach { (value, label) ->
                FilterChip(selected = s.simChoice == value, onClick = { viewModel.update { it.copy(simChoice = value) } }, label = { Text(label) })
            }
        }
        SwitchRow("Loud siren + vibration on SOS", s.sirenEnabled) { v -> viewModel.update { it.copy(sirenEnabled = v) } }
        SliderRow("Siren length", s.sirenSeconds, 10..120, "s", steps = 10) { v -> viewModel.update { it.copy(sirenSeconds = v) } }
        SwitchRow("Capture photos + video evidence", s.captureEvidence) { v -> viewModel.update { it.copy(captureEvidence = v) } }
        SliderRow("Video length", s.videoSeconds, 0..60, "s", steps = 11) { v -> viewModel.update { it.copy(videoSeconds = v) } }
        SwitchRow("Record audio evidence", s.recordAudio) { v -> viewModel.update { it.copy(recordAudio = v) } }
        SliderRow("Audio clip length", s.audioSeconds, 10..120, "s", steps = 10) { v -> viewModel.update { it.copy(audioSeconds = v) } }
        SliderRow("Live location SMS every", s.locationUpdateMinutes, 1..15, " min") { v -> viewModel.update { it.copy(locationUpdateMinutes = v) } }

        Section("Triggers (Guardian mode)")
        SwitchRow("Shake phone to send SOS", s.shakeEnabled) { v -> viewModel.update { it.copy(shakeEnabled = v) } }
        Text("Shake sensitivity: ${"%.1f".format(s.shakeSensitivity)} g (lower = more sensitive)", style = MaterialTheme.typography.bodySmall)
        Slider(value = s.shakeSensitivity, onValueChange = { v -> viewModel.update { it.copy(shakeSensitivity = v) } }, valueRange = 1.8f..4.0f)
        SwitchRow("Press power button ${SafetyService.POWER_PRESSES} times", s.powerButtonEnabled) { v -> viewModel.update { it.copy(powerButtonEnabled = v) } }
        SwitchRow("Press volume-down 4 times (app open)", s.volumeKeyEnabled) { v -> viewModel.update { it.copy(volumeKeyEnabled = v) } }

        Section("If the phone is switched off")
        Text(
            "Nothing can run while a phone is OFF. SheShield texts all contacts the moment it starts switching off, " +
                "and again right after it restarts (even before unlock). To also RESUME live tracking automatically " +
                "after a restart, allow location \"All the time\".",
            style = MaterialTheme.typography.bodySmall,
        )
        BackgroundLocationButton()

        Section("Alert server (optional)")
        SettingField(s.serverUrl, "POST endpoint (blank = off)", keyboardType = KeyboardType.Uri) { v ->
            viewModel.update { it.copy(serverUrl = v.trim()) }
        }
        Text("Each SOS is POSTed as JSON when internet is available (WorkManager retries offline). Default is httpbin.org, a demo echo server.",
            style = MaterialTheme.typography.bodySmall)

        HorizontalDivider()
        Text("SheShield ${BuildConfig.VERSION_NAME} · minSdk 23 · targetSdk 36", style = MaterialTheme.typography.bodySmall)
    }
}

/** Local text state seeded once from DataStore; every edit is persisted asynchronously. */
@Composable
private fun SettingField(
    initial: String,
    label: String,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun BackgroundLocationButton() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var granted by remember { mutableStateOf(context.hasPermission(BG_LOCATION)) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted = it }
    if (android.os.Build.VERSION.SDK_INT < 29 || granted) {
        Text("Tracking resumes automatically after a restart.", style = MaterialTheme.typography.bodySmall)
        return
    }
    androidx.compose.material3.OutlinedButton(onClick = {
        // Android 11+ shows the system settings page ("Allow all the time").
        if (context.hasLocationPermission()) launcher.launch(BG_LOCATION)
    }) { Text("Allow location all the time") }
}

private const val BG_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(label: String, value: Int, range: IntRange, unit: String, steps: Int = 0, onChange: (Int) -> Unit) {
    Column {
        Text("$label: $value$unit")
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = if (steps > 0) steps else (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}
