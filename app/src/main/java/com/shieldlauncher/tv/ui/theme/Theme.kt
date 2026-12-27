package com.shieldlauncher.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ShieldColors {
    val PureBlack = Color(0xFF000000)
    val DeepBackdrop = Color(0xFF07080C)

    // Warm frosted dark-glass surfaces
    val DockGlass = Color(0x8A111218)
    val PillGlass = Color(0x7A14151C)
    val PillGlassFocused = Color(0xB826211A)
    val ModalGlass = Color(0xE013141B)
    val TileSurface = Color(0xCC161820)

    // Glass hairline borders
    val GlassBorder = Color(0x2EFFFFFF)
    val GlassHighlight = Color(0x1CFFE8C2)

    // Warm golden-amber focus & update accents
    val AmberPrimary = Color(0xFFF5B041)
    val AmberBright = Color(0xFFFDE68A)
    val AmberGlow = Color(0x88F59E0B)
    val AmberFill = Color(0x36F59E0B)
    val AmberBorder = Color(0xF5FBBF24)

    // Status tints
    val OnlineGreen = Color(0xFF4ADE80)
    val OfflineRed = Color(0xFFF87171)

    // Typography hierarchy
    val TextPrimary = Color(0xFFF9F7F4)
    val TextSecondary = Color(0xCCDAD5CC)
    val TextMuted = Color(0x94B5AEA3)
}

private val ShieldDarkColorScheme = darkColorScheme(
    primary = ShieldColors.AmberPrimary,
    onPrimary = Color(0xFF1A1205),
    background = ShieldColors.DeepBackdrop,
    onBackground = ShieldColors.TextPrimary,
    surface = ShieldColors.TileSurface,
    onSurface = ShieldColors.TextPrimary,
    surfaceVariant = ShieldColors.ModalGlass,
    onSurfaceVariant = ShieldColors.TextSecondary,
)

private val ShieldTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 42.sp,
        fontWeight = FontWeight.ExtraLight,
        letterSpacing = (-1.0).sp,
        color = ShieldColors.TextPrimary,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium,
        color = ShieldColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = ShieldColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        color = ShieldColors.TextSecondary,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        color = ShieldColors.TextPrimary,
    ),
)

@Composable
fun ShieldLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShieldDarkColorScheme,
        typography = ShieldTypography,
        content = content,
    )
}
