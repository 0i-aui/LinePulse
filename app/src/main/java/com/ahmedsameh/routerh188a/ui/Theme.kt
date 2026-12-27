package com.ahmedsameh.routerh188a.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VodafoneRed = Color(0xFFE60000)
private val VodafoneRedDark = Color(0xFFFF5449)

private val LightColors = lightColorScheme(
    primary = VodafoneRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF535F70),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7E3F7),
    onSecondaryContainer = Color(0xFF101C2B),
    tertiary = Color(0xFF1B6D3D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFA5F5BC),
    onTertiaryContainer = Color(0xFF00210E),
    background = Color(0xFFFBF8F8),
    onBackground = Color(0xFF1C1B1B),
    surface = Color(0xFFFBF8F8),
    onSurface = Color(0xFF1C1B1B),
    surfaceVariant = Color(0xFFF0E6E5),
    onSurfaceVariant = Color(0xFF524342),
)

private val DarkColors = darkColorScheme(
    primary = VodafoneRedDark,
    onPrimary = Color(0xFF690005),
    primaryContainer = Color(0xFF93000A),
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD7E3F7),
    tertiary = Color(0xFF8AD8A1),
    onTertiary = Color(0xFF00391B),
    tertiaryContainer = Color(0xFF00522A),
    onTertiaryContainer = Color(0xFFA5F5BC),
    background = Color(0xFF141313),
    onBackground = Color(0xFFE6E1E1),
    surface = Color(0xFF141313),
    onSurface = Color(0xFFE6E1E1),
    surfaceVariant = Color(0xFF3A2E2E),
    onSurfaceVariant = Color(0xFFD7C2C0),
)

// One UI 9 style: soft, big rounded surfaces with bold, tight titles.
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val AppTypography = Typography().let { base ->
    base.copy(
        titleLarge = base.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.copy(letterSpacing = 0.sp),
    )
}

@Composable
fun RouterH188aTheme(
    themeMode: com.ahmedsameh.routerh188a.data.ThemeMode = com.ahmedsameh.routerh188a.data.ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        com.ahmedsameh.routerh188a.data.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        com.ahmedsameh.routerh188a.data.ThemeMode.LIGHT -> false
        com.ahmedsameh.routerh188a.data.ThemeMode.DARK -> true
    }
    val colorScheme = if (isDark) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
