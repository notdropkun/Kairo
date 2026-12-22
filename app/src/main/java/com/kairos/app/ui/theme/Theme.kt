package com.kairos.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalHapticFeedback
import com.kairos.app.ui.bits.HapticManager
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode

@Immutable
data class KairosColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val gold: Color,
    val emerald: Color,
    val danger: Color
)

val LocalKairosColors = staticCompositionLocalOf {
    paletteFor(ThemeMode.DARK, DarkAccent.BLUE, LightAccent.INDIGO_INK)
}

fun paletteFor(
    mode: ThemeMode,
    darkAccent: DarkAccent,
    lightAccent: LightAccent
): KairosColors {
    return when (mode) {
        ThemeMode.DARK -> {
            val (accent, secondaryHighlight) = when (darkAccent) {
                DarkAccent.BLUE -> Color(0xFFA4C7FF) to Color(0xFFC4A9FF)
                DarkAccent.PURPLE -> Color(0xFFC4A9FF) to Color(0xFFA4C7FF)
                DarkAccent.MERCURY -> Color(0xFFD2DCE3) to Color(0xFF818F9B)
            }
            KairosColors(
                isDark = true,
                background = Color(0xFF101114),
                surface = Color(0xFF17191E),
                surfaceElevated = Color(0xFF1D222A),
                border = Color(0xFF282E38),
                textPrimary = Color(0xFFE8E8E8),
                textSecondary = Color(0xFF858585),
                accent = accent,
                accentSoft = accent.copy(alpha = 0.14f),
                onAccent = Color(0xFF101114),
                gold = secondaryHighlight,
                emerald = Color(0xFF34A87F),
                danger = Color(0xFFC96279)
            )
        }
        ThemeMode.LIGHT -> {
            val (accent, onAccent) = when (lightAccent) {
                LightAccent.INDIGO_INK -> Color(0xFF3B5BDB) to Color(0xFFFFFFFF)
                LightAccent.FOREST_SAGE -> Color(0xFF1F7A5C) to Color(0xFFFFFFFF)
            }
            KairosColors(
                isDark = false,
                background = Color(0xFFF7F8FA),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEEF1F6),
                border = Color(0xFFDDE3EC),
                textPrimary = Color(0xFF111827),
                textSecondary = Color(0xFF5A6578),
                accent = accent,
                accentSoft = accent.copy(alpha = 0.11f),
                onAccent = onAccent,
                gold = Color(0xFFD97706),
                emerald = Color(0xFF059669),
                danger = Color(0xFFE11D48)
            )
        }
    }
}

private val KairosTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun KairosTheme(
    themeMode: ThemeMode,
    darkAccent: DarkAccent,
    lightAccent: LightAccent,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = paletteFor(themeMode, darkAccent, lightAccent)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    }

    val systemHaptics = LocalHapticFeedback.current
    val enabled = rememberUpdatedState(hapticsEnabled)
    val manager = remember(systemHaptics) { HapticManager(systemHaptics) { enabled.value } }
    CompositionLocalProvider(LocalKairosColors provides palette, LocalHapticFeedback provides manager) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KairosTypography,
            content = content
        )
    }
}
