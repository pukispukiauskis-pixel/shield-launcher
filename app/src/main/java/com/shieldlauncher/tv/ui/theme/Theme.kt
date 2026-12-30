package com.shieldlauncher.tv.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ShieldColors {
    val PureBlack = Color(0xFF000000)
    val DeepBackdrop = Color(0xFF06070B)

    // Frosted OLED dark-glass surfaces
    val DockGlass = Color(0x8C0E1016)
    val StripGlass = Color(0x800D0F16)
    val DrawerScrim = Color(0xEB08090E)
    val PillGlass = Color(0x7812141B)
    val PillGlassFocused = Color(0xC22A1A0C)
    val ModalGlass = Color(0xE812131A)
    val TileSurface = Color(0xCC15171F)

    // Glass hairline borders
    val GlassBorder = Color(0x2EFFFFFF)
    val GlassHighlight = Color(0x22FFD699)

    // Glowing warm orange-amber focus accents
    val FocusOrange = Color(0xFFFF8C24)
    val AmberPrimary = Color(0xFFF59E0B)
    val AmberBright = Color(0xFFFFD88A)
    val AmberGlow = Color(0x9EFF8010)
    val AmberFill = Color(0x38FF8C24)
    val AmberBorder = Color(0xFAFF962E)

    // Status tints
    val OnlineGreen = Color(0xFF4ADE80)
    val OfflineRed = Color(0xFFF87171)

    // Typography hierarchy
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xD9E4E0D8)
    val TextMuted = Color(0x9EBAB3A8)
}

private val ShieldDarkColorScheme = darkColorScheme(
    primary = ShieldColors.FocusOrange,
    onPrimary = Color(0xFF1A0E03),
    background = ShieldColors.DeepBackdrop,
    onBackground = ShieldColors.TextPrimary,
    surface = ShieldColors.TileSurface,
    onSurface = ShieldColors.TextPrimary,
    surfaceVariant = ShieldColors.ModalGlass,
    onSurfaceVariant = ShieldColors.TextSecondary,
)

private val ShieldTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 46.sp,
        fontWeight = FontWeight.Bold,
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

val LocalAccentColor = compositionLocalOf { ShieldColors.FocusOrange }

fun Color.accentGlow(): Color = copy(alpha = 0.62f)
fun Color.accentFill(): Color = copy(alpha = 0.22f)
fun Color.accentBright(): Color = lerp(this, Color.White, 0.42f)
fun Color.accentFocusedGlass(): Color = lerp(Color(0xFF14161E), this, 0.24f).copy(alpha = 0.78f)
fun Color.accentDarkPillBg(alpha: Float = 0.80f): Color = lerp(Color(0xFF0E1016), this, 0.16f).copy(alpha = alpha)

@Composable
fun ShieldLauncherTheme(
    accentColor: Color = ShieldColors.FocusOrange,
    content: @Composable () -> Unit,
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 700),
        label = "adaptiveAccentColor",
    )

    CompositionLocalProvider(LocalAccentColor provides animatedAccent) {
        MaterialTheme(
            colorScheme = ShieldDarkColorScheme.copy(primary = animatedAccent),
            typography = ShieldTypography,
            content = content,
        )
    }
}
