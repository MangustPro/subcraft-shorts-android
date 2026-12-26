package com.mangustpro.subcraft.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SubCraftColors {
    val BgDark = Color(0xFF090B10)
    val SurfaceDark = Color(0xFF121621)
    val SurfaceElevated = Color(0xFF1A2030)
    val SurfaceCard = Color(0xFF151A27)
    val Border = Color(0xFF273046)
    val AccentYellow = Color(0xFFFFD23F)
    val AccentYellowDark = Color(0xFF0A0C12)
    val AccentCoral = Color(0xFFF97362)
    val AccentBlue = Color(0xFF3B82F6)
    val AccentGreen = Color(0xFF22C55E)
    val AccentRed = Color(0xFFF43F5E)
    val TextPrimary = Color(0xFFF5F7FB)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val SubCraftDarkScheme = darkColorScheme(
    primary = SubCraftColors.AccentYellow,
    onPrimary = SubCraftColors.AccentYellowDark,
    secondary = SubCraftColors.AccentCoral,
    onSecondary = Color.White,
    tertiary = SubCraftColors.AccentGreen,
    background = SubCraftColors.BgDark,
    onBackground = SubCraftColors.TextPrimary,
    surface = SubCraftColors.SurfaceDark,
    onSurface = SubCraftColors.TextPrimary,
    surfaceVariant = SubCraftColors.SurfaceElevated,
    onSurfaceVariant = SubCraftColors.TextSecondary,
    outline = SubCraftColors.Border,
    error = SubCraftColors.AccentRed,
    onError = Color.White
)

@Composable
fun SubCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SubCraftDarkScheme,
        content = content
    )
}
