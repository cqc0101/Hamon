package dev.hamon.wifi.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class ThemePaletteTest {
    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance(); val b = second.luminance()
        return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
    }
    @Test fun allEightPalettesHaveLegibleTextAndDistinctAccent() {
        for (dark in listOf(false, true)) {
            assertEquals(4, ThemeAccent.entries.map { hamonColors(dark, it).primary }.distinct().size)
            ThemeAccent.entries.forEach { accent ->
                val palette = hamonColors(dark, accent)
                assertTrue("$dark $accent primary", contrast(palette.primary, palette.surface) >= 4.5f)
                assertTrue("$dark $accent body", contrast(palette.onSurface, palette.surface) >= 7f)
            }
        }
    }
    @Test fun systemAndManualModeResolveIndependently() {
        assertFalse(ThemeMode.LIGHT.isDark(true))
        assertTrue(ThemeMode.DARK.isDark(false))
        assertFalse(ThemeMode.SYSTEM.isDark(false))
        assertTrue(ThemeMode.SYSTEM.isDark(true))
    }
}
