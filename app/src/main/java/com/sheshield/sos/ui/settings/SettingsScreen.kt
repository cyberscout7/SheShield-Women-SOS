@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sheshield.sos.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.BuildConfig
import com.sheshield.sos.core.CallTarget
import com.sheshield.sos.core.hasLocationPermission
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.service.VolumeKeyService
import com.sheshield.sos.ui.theme.SafeGreen
import com.sheshield.sos.ui.theme.SosRed
import kotlin.math.roundToInt

/**
 * Settings grouped by what the user is trying to do. Each group is a card with an icon,
 * a one-line summary of its current state, and expands to show simple toggles.
 * Every change is saved automatically (no Save button).
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenSetup: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
) {
    val loaded by viewModel.settings.collectAsStateWithLifecycle()
    val s = loaded ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val context = LocalContext.current
    val update = viewModel::update
    val volumeReady = remember { VolumeKeyService.isEnabled(context) }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Changes save automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // 1. Setup shortcut, always first.
        Card(
            onClick = onOpenSetup,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.CheckCircle, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Safety setup checklist", fontWeight = FontWeight.Bold)
                    Text("Permissions, background running and app-closed SOS, all in one place", style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(20.dp))
            }
        }

        // 2. How SOS can be started.
        SettingsGroup(
            icon = Icons.Filled.PlayArrow, tint = SosRed,
            title = "Ways to start SOS",
            summary = listOfNotNull(
                "SOS button",
                "shake".takeIf { s.shakeEnabled },
                "power x${SafetyService.POWER_PRESSES}".takeIf { s.powerButtonEnabled },
                "volume-down x${VolumeKeyService.VOLUME_PRESSES}".takeIf { s.volumeKeyEnabled },
            ).joinToString(", "),
            initiallyOpen = true,
        ) {
            ToggleRow("Shake the phone", "Works with the app closed and the screen locked (Guardian mode on)", s.shakeEnabled) { v -> update { it.copy(shakeEnabled = v) } }
            if (s.shakeEnabled) {
                val label = when {
                    s.shakeSensitivity < 2.4f -> "Very sensitive"
                    s.shakeSensitivity < 3.2f -> "Normal"
                    else -> "Hard shake only"
                }
                LabeledSlider("Shake strength needed", label) {
                    Slider(value = s.shakeSensitivity, onValueChange = { v -> update { it.copy(shakeSensitivity = v) } }, valueRange = 1.8f..4.0f)
                }
            }
            ToggleRow("Press power button ${SafetyService.POWER_PRESSES} times", "Quick presses within 3 seconds", s.powerButtonEnabled) { v -> update { it.copy(powerButtonEnabled = v) } }
            ToggleRow(
                "Press volume-down ${VolumeKeyService.VOLUME_PRESSES} times",
                if (volumeReady) "Works with the app closed" else "Works only in the app until you turn on Accessibility in Safety setup",
                s.volumeKeyEnabled,
            ) { v -> update { it.copy(volumeKeyEnabled = v) } }
            if (s.volumeKeyEnabled && !volumeReady) {
                OutlinedButton(onClick = onOpenSetup) { Text("Make it work with the app closed") }
            }
            StepSlider("Countdown before sending", s.countdownSeconds, 0..10, "s", hint = "Time to cancel a false alarm. 0 = send instantly") { v -> update { it.copy(countdownSeconds = v) } }
        }

        // 3. What happens during SOS.
        SettingsGroup(
            icon = Icons.Filled.Notifications, tint = SosRed,
            title = "Alarm: siren, vibration and calls",
            summary = listOfNotNull(
                "siren ${s.sirenSeconds}s".takeIf { s.sirenEnabled },
                "auto-call ${callTargetLabel(s.callTarget).lowercase()}".takeIf { s.autoCall112 },
            ).ifEmpty { listOf("silent") }.joinToString(", "),
        ) {
            ToggleRow("Loud siren + vibration", "Plays at full alarm volume, even on silent", s.sirenEnabled) { v -> update { it.copy(sirenEnabled = v) } }
            if (s.sirenEnabled) StepSlider("Siren length", s.sirenSeconds, 10..120, "s", steps = 10) { v -> update { it.copy(sirenSeconds = v) } }
            HorizontalDivider()
            ToggleRow("Auto-call during SOS", "Starts the call instantly, no SIM popup", s.autoCall112) { v -> update { it.copy(autoCall112 = v) } }
            if (s.autoCall112) {
                Text("Who to call", style = MaterialTheme.typography.labelLarge)
                ChipRow(CallTarget.entries.map { it to callTargetLabel(it) }, s.callTarget) { t -> update { it.copy(callTarget = t) } }
                if (s.callTarget == CallTarget.EMERGENCY_NUMBER) {
                    TextSetting(s.emergencyNumber, "Emergency number", keyboardType = KeyboardType.Phone) { v ->
                        update { it.copy(emergencyNumber = v.filter(Char::isDigit).take(12).ifEmpty { "112" }) }
                    }
                }
            }
        }

        // 4. Contacts & message.
        SettingsGroup(
            icon = Icons.Filled.Person, tint = MaterialTheme.colorScheme.primary,
            title = "You, your contacts and the SOS message",
            summary = if (s.userName.isBlank()) "Add your name so contacts know it's you" else "Signed as ${s.userName}",
        ) {
            TextSetting(s.userName, "Your name (shown in SOS SMS)") { v -> update { it.copy(userName = v) } }
            TextSetting(s.messageTemplate, "SOS message", singleLine = false) { v -> update { it.copy(messageTemplate = v) } }
            Text("Your live location link is added automatically. SMS, calls and the link go to ALL contacts.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onOpenContacts) { Text("Manage emergency contacts") }
        }

        // 5. Live location.
        SettingsGroup(
            icon = Icons.Filled.LocationOn, tint = SafeGreen,
            title = "Live location",
            summary = "SMS on every 100 m moved, or every ${s.locationUpdateMinutes} min",
        ) {
            StepSlider("Send an update at least every", s.locationUpdateMinutes, 1..15, " min", hint = "Updates are also sent whenever you move 100 m") { v -> update { it.copy(locationUpdateMinutes = v) } }
            HorizontalDivider()
            Text("If the phone is switched off", fontWeight = FontWeight.SemiBold)
            Text(
                "No app can run while a phone is OFF. SheShield texts all contacts the moment it starts switching off, " +
                    "and again right after it restarts (even before unlock).",
                style = MaterialTheme.typography.bodySmall,
            )
            BackgroundLocationButton()
        }

        // 6. Evidence.
        SettingsGroup(
            icon = Icons.Filled.Edit, tint = MaterialTheme.colorScheme.tertiary,
            title = "Evidence: photos, video and audio",
            summary = listOfNotNull(
                "photos + ${s.videoSeconds}s video".takeIf { s.captureEvidence },
                "${s.audioSeconds}s audio".takeIf { s.recordAudio },
            ).ifEmpty { listOf("off") }.joinToString(", "),
        ) {
            ToggleRow("Photos + video (back and front camera)", "With sound and location; siren is paused while recording", s.captureEvidence) { v -> update { it.copy(captureEvidence = v) } }
            if (s.captureEvidence) StepSlider("Total video length", s.videoSeconds, 0..60, "s", steps = 11, hint = "Split between back and front camera. 0 = photos only") { v -> update { it.copy(videoSeconds = v) } }
            ToggleRow("Record audio", "Noise-cancelled voice recording", s.recordAudio) { v -> update { it.copy(recordAudio = v) } }
            if (s.recordAudio) StepSlider("Audio length", s.audioSeconds, 10..120, "s", steps = 10) { v -> update { it.copy(audioSeconds = v) } }
            Text("Saved in History, where you can send each file to a contact on WhatsApp in one tap.", style = MaterialTheme.typography.bodySmall)
        }

        // 7. Dual SIM.
        SettingsGroup(
            icon = Icons.Filled.Call, tint = MaterialTheme.colorScheme.primary,
            title = "SIM card",
            summary = when (s.simChoice) { 1 -> "Always SIM 1"; 2 -> "Always SIM 2"; else -> "Auto (your default calling SIM)" },
        ) {
            Text("Used for SOS calls and SMS on dual-SIM phones, so Android never asks which SIM.", style = MaterialTheme.typography.bodySmall)
            ChipRow(listOf(0 to "Auto", 1 to "SIM 1", 2 to "SIM 2"), s.simChoice) { v -> update { it.copy(simChoice = v) } }
        }

        // 8. Advanced.
        SettingsGroup(
            icon = Icons.Filled.Settings, tint = Color.Gray,
            title = "Advanced",
            summary = if (s.serverUrl.isBlank()) "Alert server off" else "Alert server on",
        ) {
            TextSetting(s.serverUrl, "Alert server URL (blank = off)", keyboardType = KeyboardType.Uri) { v -> update { it.copy(serverUrl = v.trim()) } }
            Text(
                "Each SOS and its evidence are also sent to this server as JSON when internet is available (retries when offline). " +
                    "The default is httpbin.org, a demo server.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Text(
            "SheShield ${BuildConfig.VERSION_NAME}  |  Android ${Build.VERSION.RELEASE}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
    }
}

private fun callTargetLabel(t: CallTarget) = when (t) {
    CallTarget.ALL_CONTACTS -> "All contacts"
    CallTarget.PRIMARY_CONTACT -> "Primary only"
    CallTarget.EMERGENCY_NUMBER -> "112"
}

/** A card with an icon, title and live summary; tap to expand its controls. */
@Composable
private fun SettingsGroup(
    icon: ImageVector,
    tint: Color,
    title: String,
    summary: String,
    initiallyOpen: Boolean = false,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Card(Modifier.fillMaxWidth().animateContentSize()) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(icon, tint)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Collapse" else "Expand")
            }
            AnimatedVisibility(open) {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { content() }
            }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Surface(shape = CircleShape, color = tint.copy(alpha = 0.15f), modifier = Modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LabeledSlider(title: String, value: String, slider: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(value, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
        slider()
    }
}

@Composable
private fun StepSlider(title: String, value: Int, range: IntRange, unit: String, steps: Int = 0, hint: String? = null, onChange: (Int) -> Unit) {
    LabeledSlider(title, "$value$unit") {
        Column {
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = if (steps > 0) steps else (range.last - range.first - 1).coerceAtLeast(0),
            )
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

/** Local text state seeded once from DataStore; every edit is persisted asynchronously. */
@Composable
private fun TextSetting(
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
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasPermission(BG_LOCATION)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (Build.VERSION.SDK_INT < 29 || granted) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.CheckCircle, null, tint = SafeGreen, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tracking resumes by itself after a restart.", style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Warning, null, tint = SosRed, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Allow location \"All the time\" to resume tracking after a restart.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
    FilledTonalButton(onClick = {
        // Android 11+ opens the system page with "Allow all the time".
        if (context.hasLocationPermission()) launcher.launch(BG_LOCATION)
    }) { Text("Allow all the time") }
}

private const val BG_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
