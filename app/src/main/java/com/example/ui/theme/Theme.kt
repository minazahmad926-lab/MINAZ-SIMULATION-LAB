package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LabDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = GlassPanel,
    onPrimaryContainer = CyberCyan,
    secondary = ElectricAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = Color(0xFF2A2110),
    onSecondaryContainer = ElectricAmber,
    tertiary = NeonEmerald,
    onTertiary = ObsidianVoid,
    error = AlertCrimson,
    onError = Color.White,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = SlateChamber,
    onSurface = TextPrimary,
    surfaceVariant = GlassPanel,
    onSurfaceVariant = TextMuted,
    outline = GlassBorder,
)

private val LabLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    secondary = ElectricAmber,
    onSecondary = ObsidianVoid,
    tertiary = NeonEmerald,
    error = AlertCrimson,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
)

@Composable
fun MinazLabTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) LabDarkColorScheme else LabLightColorScheme
    MaterialTheme(
        colorScheme = scheme,
        typography = LabTypography,
        content = content
    )
}
