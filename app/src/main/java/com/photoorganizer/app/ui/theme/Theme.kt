package com.photoorganizer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemeMode(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val previewBgHex: Long,
    val previewCardHex: Long,
    val previewAccentHex: Long,
    val isDark: Boolean
) {
    WARM_EDITORIAL(
        id = "WARM_EDITORIAL",
        displayName = "宣纸暖白",
        subtitle = "温润纸感 · 默认",
        previewBgHex = 0xFFF6F4EF,
        previewCardHex = 0xFFFFFFFF,
        previewAccentHex = 0xFFB86B4B,
        isDark = false
    ),
    PURE_WHITE(
        id = "PURE_WHITE",
        displayName = "极简纯白",
        subtitle = "通透明快",
        previewBgHex = 0xFFF5F6F8,
        previewCardHex = 0xFFFFFFFF,
        previewAccentHex = 0xFF2F6BFF,
        isDark = false
    ),
    DARK_NIGHT(
        id = "DARK_NIGHT",
        displayName = "暗夜深色",
        subtitle = "静谧护眼",
        previewBgHex = 0xFF0D0F13,
        previewCardHex = 0xFF181C24,
        previewAccentHex = 0xFFA5B4FC,
        isDark = true
    );

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: WARM_EDITORIAL
    }
}

@Immutable
data class EditorialColors(
    val background: Color,
    val card: Color,
    val softSurface: Color,
    val railSurface: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val border: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val navPillSurface: Color,
    val isDark: Boolean
)

private val WarmEditorialPalette = EditorialColors(
    background = Color(0xFFF6F4EF),
    card = Color(0xFFFFFFFF),
    softSurface = Color(0xFFECE8DF),
    railSurface = Color(0xFFFBF9F5),
    ink = Color(0xFF1E1C19),
    muted = Color(0xFF7D7870),
    accent = Color(0xFFB86B4B),
    accentSoft = Color(0x1CB86B4B), // rgba(184,107,75,0.11)
    onAccent = Color(0xFFFFFFFF),
    border = Color(0xFFE5E0D8),
    success = Color(0xFF2E7D5B),
    successSoft = Color(0x1A2E7D5B),
    danger = Color(0xFFC2413B),
    dangerSoft = Color(0x1AC2413B),
    navPillSurface = Color(0xF5FFFFFF),
    isDark = false
)

private val PureWhitePalette = EditorialColors(
    background = Color(0xFFF5F6F8),
    card = Color(0xFFFFFFFF),
    softSurface = Color(0xFFEBEEF3),
    railSurface = Color(0xFFFAFAFC),
    ink = Color(0xFF111318),
    muted = Color(0xFF6F7682),
    accent = Color(0xFF2F6BFF),
    accentSoft = Color(0x1C2F6BFF),
    onAccent = Color(0xFFFFFFFF),
    border = Color(0xFFE2E6EE),
    success = Color(0xFF1E8E5A),
    successSoft = Color(0x1A1E8E5A),
    danger = Color(0xFFD9383A),
    dangerSoft = Color(0x1AD9383A),
    navPillSurface = Color(0xF5FFFFFF),
    isDark = false
)

private val DarkNightPalette = EditorialColors(
    background = Color(0xFF0D0F13),
    card = Color(0xFF181C24),
    softSurface = Color(0xFF232834),
    railSurface = Color(0xFF13161D),
    ink = Color(0xFFF2F4F8),
    muted = Color(0xFF8E95A5),
    accent = Color(0xFFA5B4FC),
    accentSoft = Color(0x26A5B4FC),
    onAccent = Color(0xFF111524),
    border = Color(0xFF2B3140),
    success = Color(0xFF4ADE80),
    successSoft = Color(0x224ADE80),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x22F87171),
    navPillSurface = Color(0xF0181C24),
    isDark = true
)

val LocalEditorialColors = staticCompositionLocalOf { WarmEditorialPalette }

object EditorialTheme {
    val colors: EditorialColors
        @Composable get() = LocalEditorialColors.current

    @Composable
    fun switchColors(): SwitchColors {
        val c = colors
        return if (c.isDark) {
            SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent,
                checkedBorderColor = c.accent,
                uncheckedThumbColor = Color(0xFFD5DAE6),
                uncheckedTrackColor = Color(0xFF2E3545),
                uncheckedBorderColor = Color(0xFF535D73),
                disabledUncheckedThumbColor = Color(0xFF8E95A5),
                disabledUncheckedTrackColor = Color(0xFF232834),
                disabledUncheckedBorderColor = Color(0xFF3A4154)
            )
        } else {
            SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent,
                checkedBorderColor = c.accent,
                uncheckedThumbColor = Color(0xFFFFFFFF),
                uncheckedTrackColor = Color(0xFFE0DAD0),
                uncheckedBorderColor = Color(0xFFBDB5A9),
                disabledUncheckedThumbColor = Color(0xFFF7F5F0),
                disabledUncheckedTrackColor = Color(0xFFE7E2D9),
                disabledUncheckedBorderColor = Color(0xFFC8C0B4)
            )
        }
    }
}

private fun EditorialColors.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = softSurface,
        onPrimaryContainer = ink,
        secondary = muted,
        onSecondary = background,
        secondaryContainer = softSurface,
        onSecondaryContainer = ink,
        background = background,
        onBackground = ink,
        surface = card,
        onSurface = ink,
        surfaceVariant = softSurface,
        onSurfaceVariant = muted,
        outline = border,
        outlineVariant = border,
        error = danger,
        onError = Color(0xFF1B0909)
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentSoft.copy(alpha = 0.16f),
        onPrimaryContainer = ink,
        secondary = muted,
        onSecondary = Color.White,
        secondaryContainer = softSurface,
        onSecondaryContainer = ink,
        background = background,
        onBackground = ink,
        surface = card,
        onSurface = ink,
        surfaceVariant = softSurface,
        onSurfaceVariant = muted,
        outline = border,
        outlineVariant = border,
        error = danger,
        onError = Color.White
    )
}

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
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
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun PhotoOrganizerTheme(
    themeMode: AppThemeMode = AppThemeMode.WARM_EDITORIAL,
    content: @Composable () -> Unit
) {
    val palette = when (themeMode) {
        AppThemeMode.WARM_EDITORIAL -> WarmEditorialPalette
        AppThemeMode.PURE_WHITE -> PureWhitePalette
        AppThemeMode.DARK_NIGHT -> DarkNightPalette
    }
    CompositionLocalProvider(LocalEditorialColors provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = AppTypography,
            content = content
        )
    }
}
