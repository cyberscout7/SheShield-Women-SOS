package com.sheshield.sos.ui.navigation

import androidx.compose.foundation.layout.Column
import com.sheshield.sos.core.isValidPhone
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.ui.contacts.ContactsScreen
import com.sheshield.sos.ui.contacts.ContactsViewModel
import com.sheshield.sos.ui.fakecall.FakeCallSetupScreen
import com.sheshield.sos.ui.helplines.HelplinesScreen
import com.sheshield.sos.ui.history.HistoryScreen
import com.sheshield.sos.ui.history.HistoryViewModel
import com.sheshield.sos.ui.home.HomeScreen
import com.sheshield.sos.ui.home.SosViewModel
import com.sheshield.sos.ui.journey.JourneyScreen
import com.sheshield.sos.ui.settings.SettingsScreen
import com.sheshield.sos.ui.setup.SetupScreen
import com.sheshield.sos.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

/** SYLLABUS: Jetpack Compose Navigation - multi-level screens + bottom bar + passing data via ViewModels. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(
    sosViewModel: SosViewModel,
    missingPermissions: List<PermissionPolicy.PermissionInfo>,
    onGrantPermissions: () -> Unit,
    pendingRoute: String?,
    onPendingRouteHandled: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val container = LocalContext.current.appContainer
    val factory = remember(container) { appViewModelFactory(container) }
    val showMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    LaunchedEffect(pendingRoute) {
        pendingRoute?.let {
            val tab = Screen.bottomBar.firstOrNull { s -> s.route == it }
            if (tab != null) navController.navigateToTab(tab) else navController.navigate(it) { launchSingleTop = true }
            onPendingRouteHandled()
        }
    }

    val allScreens = remember { Screen.bottomBar + listOf(Screen.FakeCall, Screen.Journey, Screen.Setup) }
    val current = allScreens.firstOrNull { it.route == currentRoute } ?: Screen.Home
    val isTopLevel = current in Screen.bottomBar

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (current == Screen.Home) "SheShield SOS" else current.label) },
                navigationIcon = {
                    if (!isTopLevel) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Screen.bottomBar.forEach { screen ->
                    NavigationBarItem(
                        selected = currentRoute == screen.route,
                        onClick = { navController.navigateToTab(screen) },
                        icon = { screen.icon?.let { Icon(it, contentDescription = screen.label) } },
                        label = { Text(screen.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        NavHost(navController, startDestination = Screen.Home.route, modifier = Modifier.padding(padding)) {
            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = sosViewModel,
                    missingPermissions = missingPermissions,
                    onGrantPermissions = onGrantPermissions,
                    onOpenContacts = { navController.navigateToTab(Screen.Contacts) },
                    onOpenFakeCall = { navController.navigate(Screen.FakeCall.route) },
                    onOpenJourney = { navController.navigate(Screen.Journey.route) },
                    onOpenHelplines = { navController.navigateToTab(Screen.Helplines) },
                    onOpenSetup = { navController.navigate(Screen.Setup.route) { launchSingleTop = true } },
                )
            }
            composable(Screen.Contacts.route) {
                ContactsScreen(viewModel<ContactsViewModel>(factory = factory), showMessage)
            }
            composable(Screen.Helplines.route) { HelplinesScreen() }
            composable(Screen.History.route) { HistoryScreen(viewModel<HistoryViewModel>(factory = factory)) }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel<SettingsViewModel>(factory = factory),
                    onOpenSetup = { navController.navigate(Screen.Setup.route) { launchSingleTop = true } },
                    onOpenContacts = { navController.navigateToTab(Screen.Contacts) },
                )
            }
            composable(Screen.Setup.route) {
                val contactCount by sosViewModel.contactCount.collectAsStateWithLifecycle()
                SetupScreen(
                    contactCount,
                    onOpenContacts = { navController.navigateToTab(Screen.Contacts) },
                    onCriticalReady = { sosViewModel.restoreGuardian() },
                )
            }
            composable(Screen.FakeCall.route) {
                FakeCallSetupScreen(onSchedule = { n, d -> sosViewModel.scheduleFakeCall(n, d) }, showMessage = showMessage)
            }
            composable(Screen.Journey.route) { JourneyScreen(sosViewModel) }
        }
    }

    OnboardingDialog(sosViewModel) {
        // After the welcome dialog, walk the user through every switch on one screen.
        navController.navigate(Screen.Setup.route) { launchSingleTop = true }
    }
}

/**
 * Bottom-bar navigation. Home is the start destination, so it is handled
 * separately: the usual popUpTo(start){saveState} + restoreState pattern would
 * save the Settings/Contacts stack *under Home's key* and then "restore" it when
 * Home is tapped, so the user never got back to Home. Popping to Home fixes it.
 */
private fun NavHostController.navigateToTab(screen: Screen) {
    if (screen == Screen.Home) {
        if (!popBackStack(Screen.Home.route, inclusive = false)) {
            navigate(Screen.Home.route) { launchSingleTop = true }
        }
        return
    }
    navigate(screen.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun OnboardingDialog(viewModel: SosViewModel, onDone: () -> Unit) {
    val needed by viewModel.onboardingNeeded.collectAsStateWithLifecycle()
    if (!needed) return

    var name by rememberSaveable { mutableStateOf("") }
    var contactName by rememberSaveable { mutableStateOf("") }
    var contactPhone by rememberSaveable { mutableStateOf("") }
    val phoneError = contactPhone.isNotBlank() && !contactPhone.isValidPhone()

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Set up SheShield in 30 seconds") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "In danger? Tap SOS, shake the phone or press power 3 times. Your contacts get your live " +
                        "location by SMS (works without internet), they get a call, and a siren sounds.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Your first trusted contact", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(contactName, { contactName = it }, label = { Text("Contact name (e.g. Mom)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    contactPhone, { contactPhone = it },
                    label = { Text("Mobile number") },
                    isError = phoneError,
                    supportingText = { if (phoneError) Text("Enter a valid 10-digit mobile number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.completeOnboarding(name, contactName, contactPhone)
                    onDone()
                },
                enabled = !phoneError,
            ) { Text("Save & continue setup") }
        },
    )
}
