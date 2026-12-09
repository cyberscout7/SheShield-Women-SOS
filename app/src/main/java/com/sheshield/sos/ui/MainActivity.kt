package com.sheshield.sos.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.sheshield.sos.core.LifecycleLogger
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.PressPatternDetector
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.service.SafetyService
import com.sheshield.sos.service.VolumeKeyService
import com.sheshield.sos.ui.home.SosViewModel
import com.sheshield.sos.ui.navigation.AppNavHost
import com.sheshield.sos.ui.navigation.Screen
import com.sheshield.sos.ui.theme.SheShieldTheme

class MainActivity : ComponentActivity() {

    private val sosViewModel: SosViewModel by viewModels()
    private val volumePattern = PressPatternDetector(requiredPresses = 4, windowMillis = 3_000)

    /** Compose-observable state owned by the Activity. */
    private val missingPermissions = mutableStateOf(emptyList<PermissionPolicy.PermissionInfo>())
    private val pendingRoute = mutableStateOf<String?>(null)

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshPermissions()
        // Re-enter the foreground so newly granted camera / mic / location types take effect.
        if (SafetyService.running) SafetyService.send(this, SafetyService.ACTION_START_GUARDIAN)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycle.addObserver(LifecycleLogger("MainActivity"))

        refreshPermissions()
        if (savedInstanceState == null) {
            // Permissions are requested from the setup screen / Home card, with context
            // shown first, instead of a cold system dialog at launch.
            handleIntent(intent)
            sosViewModel.restoreGuardian()
        }

        setContent {
            SheShieldTheme {
                AppNavHost(
                    sosViewModel = sosViewModel,
                    missingPermissions = missingPermissions.value,
                    onGrantPermissions = ::requestPermissions,
                    pendingRoute = pendingRoute.value,
                    onPendingRouteHandled = { pendingRoute.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions() // user may have changed them in system settings
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_TRIGGER_SOS -> {
                val source = if (intent.getBooleanExtra(EXTRA_FROM_WIDGET, false)) TriggerSource.WIDGET else TriggerSource.SHORTCUT
                pendingRoute.value = Screen.Home.route
                sosViewModel.startCountdown(source)
            }
            ACTION_FAKE_CALL -> pendingRoute.value = Screen.FakeCall.route
        }
        // Debug builds only: hooks used by the CI screenshot workflow (scripts/screenshots.sh).
        if (com.sheshield.sos.BuildConfig.DEBUG && intent != null) {
            if (intent.getBooleanExtra("demo_seed", false)) {
                sosViewModel.completeOnboarding("Priya", "Mom", "9876543210")
                sosViewModel.addDemoContact("Sister", "9123456780")
            }
            if (intent.getBooleanExtra("demo_safe", false)) sosViewModel.imSafe()
            intent.getStringExtra("demo_route")?.let { pendingRoute.value = it }
        }
    }

    private fun refreshPermissions() {
        missingPermissions.value = PermissionPolicy.missing(Build.VERSION.SDK_INT) { hasPermission(it) }
    }

    private fun requestPermissions() {
        val toAsk = missingPermissions.value.map { it.permission }.toTypedArray()
        if (toAsk.isNotEmpty()) permissionLauncher.launch(toAsk)
    }

    /** Volume-down x4 within 3 s while the app is open -> SOS countdown. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // When the accessibility service is on it already handles the keys (even in-app).
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && sosViewModel.settings.value.volumeKeyEnabled && !VolumeKeyService.running) {
            if (volumePattern.onPress(System.currentTimeMillis())) {
                sosViewModel.startCountdown(TriggerSource.VOLUME_KEY)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val ACTION_TRIGGER_SOS = "com.sheshield.sos.action.TRIGGER_SOS"
        const val ACTION_FAKE_CALL = "com.sheshield.sos.action.FAKE_CALL"
        const val EXTRA_FROM_WIDGET = "from_widget"
    }
}
