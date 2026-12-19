package com.photoorganizer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFFC85D32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3E1202),
    secondary = Color(0xFF5D5F53),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E4D5),
    onSecondaryContainer = Color(0xFF1A1C13),
    tertiary = Color(0xFF33658A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD2E5F5),
    onTertiaryContainer = Color(0xFF0A1E2E),
    background = Color(0xFFFAF7F4),
    onBackground = Color(0xFF1E1B18),
    surface = Color(0xFFFAF7F4),
    onSurface = Color(0xFF1E1B18),
    surfaceVariant = Color(0xFFF0E8E2),
    onSurfaceVariant = Color(0xFF52443D),
    outline = Color(0xFF85746C),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB59A),
    onPrimary = Color(0xFF5D1D06),
    primaryContainer = Color(0xFF813619),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFC7C8BA),
    onSecondary = Color(0xFF303127),
    secondaryContainer = Color(0xFF46483D),
    onSecondaryContainer = Color(0xFFE3E4D5),
    tertiary = Color(0xFFA0CBE8),
    onTertiary = Color(0xFF00344D),
    tertiaryContainer = Color(0xFF164C6D),
    onTertiaryContainer = Color(0xFFD2E5F5),
    background = Color(0xFF161311),
    onBackground = Color(0xFFECE0DA),
    surface = Color(0xFF161311),
    onSurface = Color(0xFFECE0DA),
    surfaceVariant = Color(0xFF28221F),
    onSurfaceVariant = Color(0xFFD7C2B9),
    outline = Color(0xFFA08D85)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun PhotoOrganizerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
