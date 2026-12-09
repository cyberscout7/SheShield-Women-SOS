@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sheshield.sos.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.core.BackgroundHelper
import com.sheshield.sos.core.CallTarget
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.service.VolumeKeyService
import com.sheshield.sos.core.SosState
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.core.toMapsLink
import com.sheshield.sos.ui.components.SosButton
import com.sheshield.sos.ui.theme.SafeGreen
import com.sheshield.sos.ui.theme.SosRed
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import com.sheshield.sos.ui.setup.criticalSetupMissing
import com.sheshield.sos.ui.setup.recommendedSetupMissing
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    viewModel: SosViewModel,
    missingPermissions: List<PermissionPolicy.PermissionInfo>,
    onGrantPermissions: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenFakeCall: () -> Unit,
    onOpenJourney: () -> Unit,
    onOpenHelplines: () -> Unit,
    onOpenSetup: () -> Unit = {},
) {
    val state by viewModel.sosState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val contactCount by viewModel.contactCount.collectAsStateWithLifecycle()
    val guardian by viewModel.guardianRunning.collectAsStateWithLifecycle()
    val location by viewModel.lastLocation.collectAsStateWithLifecycle()
    val address by viewModel.address.collectAsStateWithLifecycle()
    val locating by viewModel.locating.collectAsStateWithLifecycle()
    val journey by viewModel.journey.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshLocation(force = false) }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (settings.userName.isBlank()) "Stay safe" else "Stay safe, ${settings.userName}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
        )

        // Re-checked on every resume so the card disappears as soon as setup is complete.
        var setupTick by remember { mutableIntStateOf(0) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) setupTick++
            }
            lifecycle.addObserver(obs)
            onDispose { lifecycle.removeObserver(obs) }
        }
        val critical = remember(setupTick, contactCount, missingPermissions) { criticalSetupMissing(context, contactCount) }
        val recommended = remember(setupTick, missingPermissions) { recommendedSetupMissing(context) }
        if (critical.isNotEmpty()) {
            WarningCard(
                title = "Finish setup (required)",
                text = "Still needed: " + critical.joinToString() + ". SOS can't reach anyone without these.",
                action = "Fix",
                onAction = onOpenSetup,
            )
        } else if (recommended > 0) {
            WarningCard(
                title = "Finish setup",
                text = "$recommended more step(s) make SOS faster and work with the app closed.",
                action = "Open",
                onAction = onOpenSetup,
            )
        }

        // SYLLABUS: exhaustive `when` over a sealed type drives the UI.
        when (val s = state) {
            is SosState.Idle, is SosState.Error -> {
                SosButton(onPress = { viewModel.startCountdown(TriggerSource.BUTTON) })
                Text(
                    "Sends SMS with your live location to $contactCount contact(s)" +
                        if (!settings.autoCall112) ""
                        else if (settings.callTarget == CallTarget.PRIMARY_CONTACT && contactCount > 0) " and calls your primary contact"
                        else " and calls ${settings.emergencyNumber}",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (s is SosState.Error) Text("Last error: ${s.message}", color = SosRed)
            }
            is SosState.Countdown -> CountdownPanel(s, onCancel = viewModel::cancelCountdown, onSendNow = viewModel::sendNow)
            is SosState.Active -> ActivePanel(s, onSafe = viewModel::imSafe, onStopSiren = viewModel::stopSiren, onShare = {
                s.lastLocationLink?.let { link -> shareText(context, "I need help! My live location: $link") }
            })
        }

        // Guardian mode toggle (shake / power button)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Guardian mode", fontWeight = FontWeight.Bold)
                    Text(
                        if (guardian) "Listening: shake phone hard or press power x${SafetyService.POWER_PRESSES}"
                        else "Turn on to trigger SOS by shaking or power button",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = settings.guardianEnabled, onCheckedChange = { on ->
                    // Guardian mode stays locked until the required setup items are done.
                    if (on && criticalSetupMissing(context, contactCount).isNotEmpty()) onOpenSetup()
                    else viewModel.setGuardian(on)
                })
            }
        }

        if (settings.volumeKeyEnabled) VolumeKeySetupCard()
        if (settings.guardianEnabled) {
            BackgroundReliabilityCard()
        }

        // Current location card
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("My location", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (locating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = { viewModel.refreshLocation() }) { Icon(Icons.Filled.Refresh, "Refresh location") }
                }
                val loc = location
                if (loc == null) {
                    Text("Location not available yet. Turn on GPS and grant location permission.")
                } else {
                    address?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    Text(
                        "%.5f, %.5f  ·  %s".format(loc.latitude, loc.longitude,
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(loc.timeMillis))),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row {
                        TextButton(onClick = { shareText(context, "My current location: ${loc.toMapsLink()}") }) {
                            Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text("Share")
                        }
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(loc.toMapsLink()))) }
                        }) { Icon(Icons.Filled.Place, null); Spacer(Modifier.width(4.dp)); Text("Open map") }
                    }
                }
            }
        }

        if (journey.active) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Safe journey to ${journey.destination.ifBlank { "destination" }}", fontWeight = FontWeight.Bold)
                    Text("Check in before ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(journey.deadlineMillis))}")
                    Button(onClick = { viewModel.endJourney() }, colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)) {
                        Text("I reached safely")
                    }
                }
            }
        }

        // Quick actions
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction(Icons.Filled.Call, "Fake call", Modifier.weight(1f), onOpenFakeCall)
            QuickAction(Icons.Filled.Place, "Safe journey", Modifier.weight(1f), onOpenJourney)
            QuickAction(Icons.Filled.Face, "Helplines", Modifier.weight(1f), onOpenHelplines)
        }
        Text(
            "Tip: press Volume-Down 4 times inside the app, add the SOS widget to your home screen, " +
                "or long-press the app icon for a shortcut.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}

/** Volume-down x4 with the app closed needs the accessibility service switched on once. */
@Composable
private fun VolumeKeySetupCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(VolumeKeyService.isEnabled(context)) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) enabled = VolumeKeyService.isEnabled(context)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    if (enabled) return
    var showSteps by rememberSaveable { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Volume-down x4 when the app is closed", fontWeight = FontWeight.Bold)
            Text("Turn on \"SheShield SOS\" in Accessibility once. It only listens for the volume key.", style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = {
                    showSteps = true
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("Turn on") }
            }
            if (showSteps) {
                Text(
                    "Accessibility > Downloaded / Installed apps > SheShield SOS > ON. If it is greyed out (Android 13+): " +
                        "Settings > Apps > SheShield SOS > ⋮ menu > \"Allow restricted settings\", then try again.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/**
 * ColorOS / MIUI etc. kill background services. Ask for the battery exemption and
 * point to the OEM auto-start screen so Guardian mode keeps listening.
 */
@Composable
private fun BackgroundReliabilityCard() {
    val context = LocalContext.current
    var exempt by remember { mutableStateOf(BackgroundHelper.isIgnoringBatteryOptimizations(context)) }
    var showHint by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exempt = BackgroundHelper.isIgnoringBatteryOptimizations(context)
    }
    if (exempt && !BackgroundHelper.isAggressiveOem) return

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Keep Guardian mode running", fontWeight = FontWeight.Bold)
            Text(
                "Your phone may stop SheShield in the background, so shake and power-button SOS would not work.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row {
                if (!exempt) {
                    TextButton(onClick = {
                        runCatching { launcher.launch(BackgroundHelper.batteryExemptionIntent(context)) }
                    }) { Text("Allow battery") }
                }
                if (BackgroundHelper.isAggressiveOem) {
                    TextButton(onClick = { showHint = true; BackgroundHelper.openAutostartSettings(context) }) { Text("Auto-start") }
                }
            }
            if (showHint) Text(BackgroundHelper.autostartHint(), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CountdownPanel(s: SosState.Countdown, onCancel: () -> Unit, onSendNow: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SosRed), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Sending SOS in", color = Color.White)
            Text("${s.secondsLeft}", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Black)
            Text("Triggered by: ${s.source.label}", color = Color.White)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                    Text("CANCEL")
                }
                Button(onClick = onSendNow, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SosRed)) {
                    Text("SEND NOW")
                }
            }
        }
    }
}

@Composable
private fun ActivePanel(s: SosState.Active, onSafe: () -> Unit, onStopSiren: () -> Unit, onShare: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SosRed), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(48.dp))
            Text("SOS ACTIVE", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
            Text("Since ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.startedAt))} · ${s.source.label}", color = Color.White)
            Spacer(Modifier.height(8.dp))
            // Clear step-by-step feedback so she knows help is on the way.
            Column(Modifier.fillMaxWidth()) {
                StatusStep(s.alertsSent, if (s.alertsSent) "SMS sent to ${s.smsSent} contact(s)" + (if (s.smsFailed > 0) " (${s.smsFailed} failed)" else "") else "Sending SMS to your contacts...")
                StatusStep(s.lastLocationLink != null, if (s.lastLocationLink != null) "Live location is being shared" else "Finding your location...")
                if (s.alertsSent) StatusStep(s.calledNumber != null, s.calledNumber?.let { "Calling $it" } ?: "Auto-call off or not allowed")
                if (s.recording) StatusStep(true, "Recording audio evidence")
                if (s.evidenceFiles > 0) StatusStep(true, "${s.evidenceFiles} photo/video evidence saved")
                if (s.sirenOn) StatusStep(true, "Siren is sounding")
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onShare, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                    Text("Share link")
                }
                Button(onClick = onSafe, colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)) { Text("I'M SAFE") }
            }
            if (s.sirenOn) TextButton(onClick = onStopSiren) { Text("Stop siren", color = Color.White) }
        }
    }
}

@Composable
private fun StatusStep(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        if (done) Icon(Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(18.dp))
        else CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WarningCard(title: String, text: String, action: String, onAction: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

internal fun shareText(context: android.content.Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
