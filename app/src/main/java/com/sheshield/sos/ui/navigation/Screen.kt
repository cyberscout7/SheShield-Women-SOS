package com.sheshield.sos.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** SYLLABUS: Sealed class for navigation destinations (exhaustive, type-safe routes). */
sealed class Screen(val route: String, val label: String, val icon: ImageVector? = null) {
    data object Home : Screen("home", "Home", Icons.Filled.Home)
    data object Contacts : Screen("contacts", "Contacts", Icons.Filled.Person)
    data object Helplines : Screen("helplines", "Helplines", Icons.Filled.Call)
    data object History : Screen("history", "History", Icons.AutoMirrored.Filled.List)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings)
    data object FakeCall : Screen("fake_call", "Fake call")
    data object Journey : Screen("journey", "Safe journey")
    data object Setup : Screen("setup", "Safety setup")

    companion object {
        val bottomBar: List<Screen> by lazy { listOf(Home, Contacts, Helplines, History, Settings) }
    }
}
