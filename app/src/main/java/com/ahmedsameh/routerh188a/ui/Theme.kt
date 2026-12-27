package com.ahmedsameh.routerh188a.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ahmedsameh.routerh188a.R
import com.ahmedsameh.routerh188a.data.ThemeMode

// Brand & Semantic Palette — One UI 9.0 Obsidian × Vodafone Crimson
private val CrimsonLight = Color(0xFFE00024)
private val CrimsonContainerLight = Color(0xFFFFE6EA)
private val CrimsonOnContainerLight = Color(0xFF4F0010)

private val CrimsonDark = Color(0xFFFF4D66)
private val CrimsonContainerDark = Color(0xFF4A0E1C)
private val CrimsonOnContainerDark = Color(0xFFFFD9E0)

private val LightColors = lightColorScheme(
    primary = CrimsonLight,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = CrimsonOnContainerLight,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF07324F),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF052E1E),
    background = Color(0xFFF1F3F8),
    onBackground = Color(0xFF10151E),
    surface = Color(0xFFF1F3F8),
    onSurface = Color(0xFF10151E),
    surfaceVariant = Color(0xFFE8ECF4),
    onSurfaceVariant = Color(0xFF535D72),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECEFF6),
    surfaceContainerHighest = Color(0xFFE0E5EF),
    outline = Color(0xFFC2C9D7),
    outlineVariant = Color(0xFFE3E7F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColors = darkColorScheme(
    primary = CrimsonDark,
    onPrimary = Color(0xFF4B0010),
    primaryContainer = CrimsonContainerDark,
    onPrimaryContainer = CrimsonOnContainerDark,
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF0B3F5E),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = Color(0xFF090C12),
    onBackground = Color(0xFFEEF2F8),
    surface = Color(0xFF090C12),
    onSurface = Color(0xFFEEF2F8),
    surfaceVariant = Color(0xFF19202D),
    onSurfaceVariant = Color(0xFF9AA6BA),
    surfaceContainerLowest = Color(0xFF06080D),
    surfaceContainerLow = Color(0xFF0F141E),
    surfaceContainer = Color(0xFF131924),
    surfaceContainerHigh = Color(0xFF1A2230),
    surfaceContainerHighest = Color(0xFF232D3F),
    outline = Color(0xFF3A465B),
    outlineVariant = Color(0xFF222B3C),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val AmoledDarkColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF080A0E),
    surfaceContainer = Color(0xFF0F131A),
    surfaceContainerHigh = Color(0xFF161C26),
    surfaceContainerHighest = Color(0xFF1E2633),
    outlineVariant = Color(0xFF1D2430),
)

@Immutable
data class RouterExtendedColors(
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroAccent: Color,
    val cardBorder: Color,
    val onlineDot: Color,
    val navBarGlass: Color,
)

private val LightExtendedColors = RouterExtendedColors(
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    heroStart = Color(0xFF111520),
    heroEnd = Color(0xFF350E1B),
    heroAccent = Color(0xFFFF3352),
    cardBorder = Color(0xFFE4E8F2),
    onlineDot = Color(0xFF10B981),
    navBarGlass = Color(0xF5FFFFFF),
)

private val DarkExtendedColors = RouterExtendedColors(
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF451A03),
    onWarningContainer = Color(0xFFFDE68A),
    heroStart = Color(0xFF131926),
    heroEnd = Color(0xFF3B101E),
    heroAccent = Color(0xFFFF4D66),
    cardBorder = Color(0xFF212A3A),
    onlineDot = Color(0xFF34D399),
    navBarGlass = Color(0xF0121822),
)

private val AmoledExtendedColors = DarkExtendedColors.copy(
    heroStart = Color(0xFF0B0E14),
    heroEnd = Color(0xFF2E0B16),
    cardBorder = Color(0xFF1D2430),
    navBarGlass = Color(0xF00B0E14),
)

val LocalRouterColors = staticCompositionLocalOf { LightExtendedColors }

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

private val RouterTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

// One UI 9.0 deep squircle corner system
private val RouterShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RouterH188aTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = when {
        isDark && amoledBlack -> AmoledDarkColors
        isDark -> DarkColors
        else -> LightColors
    }
    val extendedColors = when {
        isDark && amoledBlack -> AmoledExtendedColors
        isDark -> DarkExtendedColors
        else -> LightExtendedColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
        }
    }

    CompositionLocalProvider(LocalRouterColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RouterTypography,
            shapes = RouterShapes,
            content = content,
        )
    }
}
