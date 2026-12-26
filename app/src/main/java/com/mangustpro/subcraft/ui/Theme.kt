package com.mangustpro.subcraft.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SubCraftColors {
    val BgOled = Color(0xFF050608)
    val BgDark = Color(0xFF090B10)
    val SheetBg = Color(0xFF10131A)
    val SurfaceDark = Color(0xFF141822)
    val SurfaceElevated = Color(0xFF1C2230)
    val SurfaceCard = Color(0xFF161B26)
    val Border = Color(0xFF252C3D)
    val BorderSubtle = Color(0xFF1B202D)
    val AccentYellow = Color(0xFFFFD23F)
    val AccentYellowDark = Color(0xFF090B10)
    val AccentCoral = Color(0xFFF97362)
    val AccentBlue = Color(0xFF38BDF8)
    val AccentGreen = Color(0xFF22C55E)
    val AccentRed = Color(0xFFF43F5E)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val SubCraftDarkScheme = darkColorScheme(
    primary = SubCraftColors.AccentYellow,
    onPrimary = SubCraftColors.AccentYellowDark,
    secondary = SubCraftColors.AccentCoral,
    onSecondary = Color.White,
    tertiary = SubCraftColors.AccentGreen,
    background = SubCraftColors.BgOled,
    onBackground = SubCraftColors.TextPrimary,
    surface = SubCraftColors.SheetBg,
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
