package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val SciFiDarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    secondary = DeepCyan,
    tertiary = OrangeFlame,
    background = Color(0xFF0F1115), // Sophisticated Dark Background
    surface = Color(0xFF1E1F20),    // Sophisticated Dark Cards / Surfaces
    onPrimary = Color(0xFF0F1115),
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFFE3E2E6), // Sophisticated Dark Main Text
    onSurface = Color(0xFFE3E2E6),
    outline = CyberBorder
)

private val JetBlackColorScheme = darkColorScheme(
    primary = CyanGlow,
    secondary = DeepCyan,
    tertiary = OrangeFlame,
    background = Color.Black, // Direct true black background for maximum OLED battery savings!
    surface = Color(0xFF0F1115), // Deep charcoal for backing cards
    onPrimary = Color.Black,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFFE3E2E6),
    onSurface = Color(0xFFE3E2E6),
    outline = Color(0xFF1E1F20)
)

private val SciFiLightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40,
    background = Color(0xFFF5F7FA),
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1A1C1E),
    onSurface = Color(0xFF1A1C1E)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Default to Dark Theme as requested for maximum power saving and Jarvis look
    forceJetBlack: Boolean = true, // Battery efficient true black toggle
    dynamicColor: Boolean = false, // Disable dynamic colors, we want the premium custom neon Jarvis look!
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        darkTheme -> {
            if (forceJetBlack) JetBlackColorScheme else SciFiDarkColorScheme
        }
        else -> SciFiLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
