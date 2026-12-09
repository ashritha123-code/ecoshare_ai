package com.ecoshare.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EcoGreen500 = Color(0xFF22C55E)
val EcoGreen600 = Color(0xFF16A34A)
val EcoGreen700 = Color(0xFF15803D)
val EcoEmerald500 = Color(0xFF10B981)
val EcoMint50 = Color(0xFFF0FDF4)
val EcoMint100 = Color(0xFFDCFCE7)
val EcoDarkBg = Color(0xFF0B130E)
val EcoDarkCard = Color(0xFF121E16)

private val LightColors = lightColorScheme(
    primary = EcoGreen600,
    onPrimary = Color.White,
    primaryContainer = EcoMint100,
    onPrimaryContainer = Color(0xFF052E16),
    secondary = EcoEmerald500,
    onSecondary = Color.White,
    background = EcoMint50,
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8F5EC),
    onSurfaceVariant = Color(0xFF334155)
)

private val DarkColors = darkColorScheme(
    primary = EcoGreen500,
    onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF14532D),
    onPrimaryContainer = EcoMint100,
    secondary = EcoEmerald500,
    onSecondary = Color(0xFF052E16),
    background = EcoDarkBg,
    onBackground = Color(0xFFF1F5F9),
    surface = EcoDarkCard,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C2E22),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

@Composable
fun EcoShareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
