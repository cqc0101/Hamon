package dev.hamon.wifi.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");
    fun isDark(systemDark: Boolean): Boolean = when (this) { SYSTEM -> systemDark; LIGHT -> false; DARK -> true }
}
enum class ThemeAccent(val label: String, val light: Long, val dark: Long) {
    ICE("冰川蓝", 0xFF235B7A, 0xFF91C9E8),
    VIOLET("暮光紫", 0xFF75438D, 0xFFD4A8EC),
    JADE("青玉绿", 0xFF246B58, 0xFF91D4BA),
    AMBER("砂岩金", 0xFF815A20, 0xFFE0BE85)
}
val LocalHamonDark = staticCompositionLocalOf { true }

fun hamonColors(dark: Boolean, accent: ThemeAccent) = if (dark) {
    val primary = Color(accent.dark)
    val background = when (accent) {
        ThemeAccent.ICE -> Color(0xFF090D13)
        ThemeAccent.VIOLET -> Color(0xFF171419)
        ThemeAccent.JADE -> Color(0xFF0C1512)
        ThemeAccent.AMBER -> Color(0xFF17140F)
    }
    val surface = when (accent) {
        ThemeAccent.ICE -> Color(0xFF10161F)
        ThemeAccent.VIOLET -> Color(0xFF211B25)
        ThemeAccent.JADE -> Color(0xFF14211C)
        ThemeAccent.AMBER -> Color(0xFF221E17)
    }
    val container = when (accent) {
        ThemeAccent.ICE -> Color(0xFF183546)
        ThemeAccent.VIOLET -> Color(0xFF4A2A58)
        ThemeAccent.JADE -> Color(0xFF254739)
        ThemeAccent.AMBER -> Color(0xFF4C3C25)
    }
    darkColorScheme(primary = primary, onPrimary = background, primaryContainer = container,
        onPrimaryContainer = Color(0xFFF1EAF5), secondary = primary,
        onSecondary = background, secondaryContainer = container, onSecondaryContainer = primary,
        tertiary = primary, background = background, onBackground = Color(0xFFE9E5EC),
        surface = surface, onSurface = Color(0xFFE9E5EC), surfaceVariant = container.copy(alpha = .50f),
        onSurfaceVariant = when (accent) {
            ThemeAccent.ICE -> Color(0xFF9CAEBE)
            ThemeAccent.VIOLET -> Color(0xFFB8A9C0)
            ThemeAccent.JADE -> Color(0xFFA0B9AD)
            ThemeAccent.AMBER -> Color(0xFFBFB09A)
        }, outline = primary.copy(alpha = .40f), outlineVariant = primary.copy(alpha = .18f))
} else {
    val primary = Color(accent.light)
    val background = when (accent) {
        ThemeAccent.ICE -> Color(0xFFF0F4F7)
        ThemeAccent.VIOLET -> Color(0xFFF7F1FA)
        ThemeAccent.JADE -> Color(0xFFF0F7F2)
        ThemeAccent.AMBER -> Color(0xFFFAF5EC)
    }
    val container = when (accent) {
        ThemeAccent.ICE -> Color(0xFFD6EAF5)
        ThemeAccent.VIOLET -> Color(0xFFEEDCF6)
        ThemeAccent.JADE -> Color(0xFFD9EEE2)
        ThemeAccent.AMBER -> Color(0xFFF0E1C7)
    }
    lightColorScheme(primary = primary, onPrimary = Color.White, primaryContainer = container,
        onPrimaryContainer = primary, secondary = primary, onSecondary = Color.White,
        secondaryContainer = container, onSecondaryContainer = primary, tertiary = primary,
        background = background, onBackground = Color(0xFF26232B), surface = Color.White,
        onSurface = Color(0xFF26232B), surfaceVariant = container, onSurfaceVariant = Color(0xFF625D68),
        outline = primary.copy(alpha = .50f), outlineVariant = primary.copy(alpha = .20f))
}
