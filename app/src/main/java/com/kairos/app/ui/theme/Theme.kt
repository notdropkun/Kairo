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
            data class DarkSpec(
                val accent: Color,
                val secondary: Color,
                val bg: Color = Color(0xFF101114),
                val surface: Color = Color(0xFF17191E),
                val elevated: Color = Color(0xFF1D222A),
                val border: Color = Color(0xFF282E38)
            )
            val spec = when (darkAccent) {
                DarkAccent.BLUE -> DarkSpec(Color(0xFFA4C7FF), Color(0xFFC4A9FF))
                DarkAccent.PURPLE -> DarkSpec(Color(0xFFC4A9FF), Color(0xFFA4C7FF), Color(0xFF111016), Color(0xFF191722), Color(0xFF221E2E), Color(0xFF312B42))
                DarkAccent.MERCURY -> DarkSpec(Color(0xFFD2DCE3), Color(0xFF8E9CA8), Color(0xFF101214), Color(0xFF181B1F), Color(0xFF20252B), Color(0xFF2F363E))
                DarkAccent.EMERALD -> DarkSpec(Color(0xFF5EE3B0), Color(0xFF91C9FF), Color(0xFF0E1312), Color(0xFF141C1A), Color(0xFF1A2522), Color(0xFF273732))
                DarkAccent.CYAN -> DarkSpec(Color(0xFF6CE0FF), Color(0xFF8BAEFF), Color(0xFF0E1317), Color(0xFF141C22), Color(0xFF1B262E), Color(0xFF283844))
                DarkAccent.AMBER -> DarkSpec(Color(0xFFFFC872), Color(0xFFFF9B82), Color(0xFF14110E), Color(0xFF1D1813), Color(0xFF261F19), Color(0xFF392E24))
                DarkAccent.CORAL -> DarkSpec(Color(0xFFFF9A84), Color(0xFFFFCE8A), Color(0xFF151010), Color(0xFF1F1616), Color(0xFF291D1D), Color(0xFF3D2C2B))
                DarkAccent.ROSE -> DarkSpec(Color(0xFFFF94B8), Color(0xFFC9A9FF), Color(0xFF140F13), Color(0xFF1E161C), Color(0xFF281D25), Color(0xFF3B2B36))
                DarkAccent.MINT -> DarkSpec(Color(0xFF9EF0A6), Color(0xFF6CE0FF), Color(0xFF0F1310), Color(0xFF161C17), Color(0xFF1D251F), Color(0xFF2C382E))
            }
            KairosColors(
                isDark = true,
                background = spec.bg,
                surface = spec.surface,
                surfaceElevated = spec.elevated,
                border = spec.border,
                textPrimary = Color(0xFFF0F2F5),
                textSecondary = Color(0xFF9299A6),
                accent = spec.accent,
                accentSoft = spec.accent.copy(alpha = 0.14f),
                onAccent = Color(0xFF101114),
                gold = spec.secondary,
                emerald = Color(0xFF34A87F),
                danger = Color(0xFFDF6C84)
            )
        }
        ThemeMode.LIGHT -> {
            data class LightSpec(
                val accent: Color,
                val gold: Color,
                val bg: Color = Color(0xFFF7F8FA),
                val elevated: Color = Color(0xFFEEF1F6),
                val border: Color = Color(0xFFDDE3EC)
            )
            val spec = when (lightAccent) {
                LightAccent.INDIGO_INK -> LightSpec(Color(0xFF3B5BDB), Color(0xFFD97706))
                LightAccent.FOREST_SAGE -> LightSpec(Color(0xFF1F7A5C), Color(0xFF0F766E), Color(0xFFF4F8F6), Color(0xFFE7EFEA), Color(0xFFCFDFD6))
                LightAccent.SLATE_TEAL -> LightSpec(Color(0xFF0E7490), Color(0xFF2563EB), Color(0xFFF3F8FA), Color(0xFFE6F0F4), Color(0xFFCEE0E8))
                LightAccent.ROYAL_PLUM -> LightSpec(Color(0xFF6D28D9), Color(0xFFDB2777), Color(0xFFF7F5FA), Color(0xFFEDE8F5), Color(0xFFD8CEEB))
                LightAccent.TERRACOTTA -> LightSpec(Color(0xFFC2410C), Color(0xFFD97706), Color(0xFFFAF6F3), Color(0xFFF2E9E1), Color(0xFFE3D2C3))
                LightAccent.CRIMSON_BERRY -> LightSpec(Color(0xFFBE123C), Color(0xFF7C3AED), Color(0xFFFAF4F6), Color(0xFFF3E6EB), Color(0xFFE4CCD5))
            }
            KairosColors(
                isDark = false,
                background = spec.bg,
                surface = Color(0xFFFFFFFF),
                surfaceElevated = spec.elevated,
                border = spec.border,
                textPrimary = Color(0xFF111827),
                textSecondary = Color(0xFF5A6578),
                accent = spec.accent,
                accentSoft = spec.accent.copy(alpha = 0.12f),
                onAccent = Color(0xFFFFFFFF),
                gold = spec.gold,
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
