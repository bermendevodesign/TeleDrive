package com.bermendevodesign.teledrive.ui.theme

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

private val LightColors = lightColorScheme(
    primary = Color(0xFF2B6CB0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Color(0xFF0A2E57),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    background = Color(0xFFF7FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8EEF5),
    onSurface = Color(0xFF132238),
    onSurfaceVariant = Color(0xFF4A5D73),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FC2FF),
    onPrimary = Color(0xFF003259),
    primaryContainer = Color(0xFF1E4E7A),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFF7DD8CE),
    onSecondary = Color(0xFF003733),
    background = Color(0xFF0F1720),
    surface = Color(0xFF15202B),
    surfaceVariant = Color(0xFF243447),
    onSurface = Color(0xFFE6EEF8),
    onSurfaceVariant = Color(0xFFB8C8D9),
    error = Color(0xFFFFB4AB),
)

@Composable
fun TeleDriveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
