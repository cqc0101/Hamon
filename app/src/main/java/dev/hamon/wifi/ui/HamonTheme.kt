package dev.hamon.wifi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun HamonTheme(darkTheme: Boolean = true, accent: ThemeAccent = ThemeAccent.ICE, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalHamonDark provides darkTheme) {
        MaterialTheme(colorScheme = hamonColors(darkTheme, accent), content = content)
    }
}
