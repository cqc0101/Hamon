package dev.hamon.wifi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun HamonTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) darkColorScheme(
        primary = Color(0xFF91C9E8), onPrimary = Color(0xFF052333),
        primaryContainer = Color(0xFF183546), onPrimaryContainer = Color(0xFFD1EBFA),
        secondary = Color(0xFFAABBC9), secondaryContainer = Color(0xFF22303D),
        background = Color(0xFF090D13), onBackground = Color(0xFFE1E8EE),
        surface = Color(0xFF10161F), onSurface = Color(0xFFE1E8EE),
        surfaceVariant = Color(0xFF1B2531), onSurfaceVariant = Color(0xFF9CAEBE),
        outline = Color(0xFF405061), outlineVariant = Color(0xFF263341)
    ) else lightColorScheme(
        primary = Color(0xFF235B7A), onPrimary = Color.White,
        primaryContainer = Color(0xFFD6EAF5), onPrimaryContainer = Color(0xFF15364B),
        background = Color(0xFFF0F4F7), surface = Color(0xFFF8FAFC),
        onSurface = Color(0xFF142330), onSurfaceVariant = Color(0xFF516575),
        outlineVariant = Color(0xFFCBD6DE)
    )
    MaterialTheme(colorScheme = colors, content = content)
}
