package com.sheshield.sos.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SosRed = Color(0xFFD32F2F)
val SosRedDark = Color(0xFF9A0007)
val SafeGreen = Color(0xFF2E7D32)
val WarnAmber = Color(0xFFFFA000)

private val Light = lightColorScheme(
    primary = Color(0xFF8E24AA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E5F5),
    onPrimaryContainer = Color(0xFF4A0072),
    secondary = Color(0xFFAD1457),
    tertiary = SosRed,
    error = SosRed,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFCE93D8),
    onPrimary = Color(0xFF38004D),
    primaryContainer = Color(0xFF5C1A73),
    onPrimaryContainer = Color(0xFFF3E5F5),
    secondary = Color(0xFFF48FB1),
    tertiary = Color(0xFFEF9A9A),
    error = Color(0xFFEF9A9A),
)

@Composable
fun SheShieldTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    // Brand colours on every API level (no dynamic colour) so the SOS red is always consistent.
    MaterialTheme(
        colorScheme = if (darkTheme) Dark else Light,
        content = content,
    )
}

@Suppress("unused")
private val isDynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
