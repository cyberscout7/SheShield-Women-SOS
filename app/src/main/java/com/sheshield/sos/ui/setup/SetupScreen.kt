package com.sheshield.sos.ui.setup

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.BackgroundHelper
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasLocationPermission
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.location.LocationTracker
import com.sheshield.sos.service.VolumeKeyService
import com.sheshield.sos.ui.theme.SafeGreen
import com.sheshield.sos.ui.theme.SosRed

/** One row of the setup checklist. */
data class SetupItem(
    val id: String,
    val title: String,
    val why: String,
    val done: Boolean,
    val critical: Boolean,
    val action: String,
    val onAction: () -> Unit,
    val help: String? = null,
    /** Show the help steps without tapping "Not working?" (used when Android is known to block it). */
    val helpOpen: Boolean = false,
)

/**
 * Android never lets an app switch its own permissions on, so "forced by default" is
 * impossible. This guided checklist gets every switch turned on in a couple of minutes:
 * each row deep-links to the exact screen and turns green automatically when you return.
 */
@Composable
fun SetupScreen(contactCount: Int, onOpenContacts: () -> Unit, onCriticalReady: () -> Unit = {}) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var refresh by remember { mutableIntStateOf(0) }

    // Re-check everything each time the user comes back from a settings page.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val prefs = remember { context.getSharedPreferences("setup", Context.MODE_PRIVATE) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val activityLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }

    /** Ask in-app; if Android won't show the dialog any more (denied twice / restricted) open App info. */
    fun ask(vararg perms: String) {
        val key = "asked_" + perms.first()
        val asked = prefs.getBoolean(key, false)
        val blocked = asked && activity != null && perms.none { activity.shouldShowRequestPermissionRationale(it) }
        if (blocked) openAppSettings(context) else {
            prefs.edit().putBoolean(key, true).apply()
            permissionLauncher.launch(arrayOf(*perms))
        }
    }

    val restrictedHelp = "Seeing \"App was denied access\" or \"Restricted setting\"? Android blocks SMS and Accessibility " +
        "for apps installed from an APK file (not for Play Store / USB installs). Unlock it once:\n" +
        "1. Tap \"Open App info\" below\n" +
        "2. Tap the ⋮ menu (top-right corner)\n" +
        "3. Tap \"Allow restricted settings\" and confirm with your PIN / fingerprint\n" +
        "4. Come back here and tap Allow again\n" +
        "No ⋮ menu? First tap Allow here once (so Android shows the block), then try again."

    val items = remember(refresh, contactCount) {
        val tracker = LocationTracker(context)
        buildList {
            add(SetupItem("contacts", "Add an emergency contact", "Who gets your SOS SMS, calls and live location",
                contactCount > 0, critical = true, action = "Add", onAction = onOpenContacts))
            add(SetupItem("location", "Location permission (Precise)", "Puts your exact location in every SOS",
                context.hasLocationPermission(), critical = true, action = "Allow",
                onAction = { ask(PermissionPolicy.FINE_LOCATION, PermissionPolicy.COARSE_LOCATION) }))
            add(SetupItem("gps", "Location (GPS) switched on", "GPS must be on to find you",
                tracker.isLocationEnabled, critical = false, action = "Turn on",
                onAction = { activityLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }))
            add(SetupItem("sms", "Send SMS", "SOS reaches contacts even without internet",
                context.hasPermission(PermissionPolicy.SEND_SMS), critical = true, action = "Allow",
                onAction = { ask(PermissionPolicy.SEND_SMS) }, help = restrictedHelp,
                helpOpen = Build.VERSION.SDK_INT >= 33 && prefs.getBoolean("asked_" + PermissionPolicy.SEND_SMS, false)))
            add(SetupItem("call", "Phone calls", "Auto-calls your contacts one by one",
                context.hasPermission(PermissionPolicy.CALL_PHONE), critical = false, action = "Allow",
                onAction = { ask(PermissionPolicy.CALL_PHONE) }))
            add(SetupItem("sim", "SIM selection (dual-SIM)", "Calls start instantly, no \"which SIM?\" popup",
                context.hasPermission(PermissionPolicy.READ_PHONE_STATE), critical = false, action = "Allow",
                onAction = { ask(PermissionPolicy.READ_PHONE_STATE) }))
            if (Build.VERSION.SDK_INT >= 33) {
                add(SetupItem("notif", "Notifications", "Shows SOS status, fake calls and evidence",
                    context.hasPermission(PermissionPolicy.POST_NOTIFICATIONS), critical = false, action = "Allow",
                    onAction = { ask(PermissionPolicy.POST_NOTIFICATIONS) }))
            }
            add(SetupItem("mic", "Microphone", "Records audio evidence",
                context.hasPermission(PermissionPolicy.RECORD_AUDIO), critical = false, action = "Allow",
                onAction = { ask(PermissionPolicy.RECORD_AUDIO) }))
            add(SetupItem("camera", "Camera", "Takes photo and video evidence",
                context.hasPermission(PermissionPolicy.CAMERA), critical = false, action = "Allow",
                onAction = { ask(PermissionPolicy.CAMERA) }))
            add(SetupItem("volume", "Volume-down x4 with app closed", "Turn on \"SheShield SOS\" in Accessibility",
                VolumeKeyService.isEnabled(context), critical = false, action = "Open",
                onAction = { activityLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                help = "Accessibility > Installed / Downloaded apps > SheShield SOS > ON.\n$restrictedHelp"))
            add(SetupItem("battery", "Run in background (battery)", "Stops your phone from killing SOS protection",
                BackgroundHelper.isIgnoringBatteryOptimizations(context), critical = false, action = "Allow",
                onAction = { runCatching { activityLauncher.launch(BackgroundHelper.batteryExemptionIntent(context)) } }))
            if (BackgroundHelper.isAggressiveOem) {
                add(SetupItem("autostart", "Auto-start (${Build.MANUFACTURER})", "Needed on ${Build.MANUFACTURER} phones",
                    prefs.getBoolean("autostart_done", false), critical = false, action = "Open",
                    onAction = {
                        BackgroundHelper.openAutostartSettings(context)
                        prefs.edit().putBoolean("autostart_done", true).apply()
                    },
                    help = BackgroundHelper.autostartHint()))
            }
            if (Build.VERSION.SDK_INT >= 29) {
                add(SetupItem("bg_location", "Location \"Allow all the time\"", "Resumes tracking by itself after a restart",
                    context.hasPermission("android.permission.ACCESS_BACKGROUND_LOCATION"), critical = false, action = "Allow",
                    onAction = {
                        if (context.hasLocationPermission()) ask("android.permission.ACCESS_BACKGROUND_LOCATION")
                        else ask(PermissionPolicy.FINE_LOCATION, PermissionPolicy.COARSE_LOCATION)
                    }))
            }
        }
    }

    val done = items.count { it.done }
    val criticalDone = items.filter { it.critical }.all { it.done }
    // As soon as the basics are in place, switch Guardian (shake / power SOS) on automatically.
    androidx.compose.runtime.LaunchedEffect(criticalDone) { if (criticalDone) onCriticalReady() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Safety setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Android doesn't let any app switch these on by itself. Tap each button, allow it, and come back. " +
                "Items turn green automatically. Items marked (required) must be done before Guardian mode can be switched on; the rest make SOS faster and more reliable.",
            style = MaterialTheme.typography.bodyMedium,
        )
        LinearProgressIndicator(progress = { done / items.size.toFloat() }, modifier = Modifier.fillMaxWidth())
        Text("$done of ${items.size} done", style = MaterialTheme.typography.labelLarge)
        items.forEach { SetupRow(it) }
    }
}

@Composable
private fun SetupRow(item: SetupItem) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (item.done) SafeGreen.copy(alpha = 0.10f)
            else if (item.critical) SosRed.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (item.done) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
                    tint = if (item.done) SafeGreen else if (item.critical) SosRed else Color.Gray,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title + if (item.critical && !item.done) "  (required)" else "", fontWeight = FontWeight.SemiBold)
                    Text(item.why, style = MaterialTheme.typography.bodySmall)
                }
                if (!item.done) FilledTonalButton(onClick = item.onAction) { Text(item.action) }
            }
            if (!item.done && item.help != null) {
                var open by remember(item.helpOpen) { androidx.compose.runtime.mutableStateOf(item.helpOpen) }
                val context = LocalContext.current
                TextButton(onClick = { open = !open }) { Text(if (open) "Hide steps" else "Not working? Show steps") }
                if (open) {
                    Text(item.help, style = MaterialTheme.typography.bodySmall)
                    if (item.help.contains("Allow restricted settings")) {
                        FilledTonalButton(onClick = { openAppSettings(context) }, modifier = Modifier.padding(top = 6.dp)) { Text("Open App info") }
                    }
                }
            }
        }
    }
}

/** Critical items only - used to block Guardian mode until the basics work. */
fun criticalSetupMissing(context: Context, contactCount: Int): List<String> = buildList {
    if (contactCount == 0) add("an emergency contact")
    if (!context.hasLocationPermission()) add("location permission")
    if (!context.hasPermission(PermissionPolicy.SEND_SMS)) add("SMS permission")
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Recommended (non-blocking) items still open - drives the Home "Finish setup" card. */
fun recommendedSetupMissing(context: Context): Int {
    var n = 0
    if (!context.hasPermission(PermissionPolicy.CALL_PHONE)) n++
    if (!context.hasPermission(PermissionPolicy.CAMERA)) n++
    if (!context.hasPermission(PermissionPolicy.RECORD_AUDIO)) n++
    if (Build.VERSION.SDK_INT >= 33 && !context.hasPermission(PermissionPolicy.POST_NOTIFICATIONS)) n++
    if (!VolumeKeyService.isEnabled(context)) n++
    if (!BackgroundHelper.isIgnoringBatteryOptimizations(context)) n++
    return n
}

/** Non-UI check used by services: are contacts + location + SMS in place so a shake SOS can actually alert someone? */
suspend fun guardianReady(context: Context): Boolean {
    val count = context.appContainer.contacts.all().size
    return criticalSetupMissing(context, count).isEmpty()
}
