package dev.hamon.wifi.data

import dev.hamon.wifi.ui.ThemeAccent
import dev.hamon.wifi.ui.ThemeMode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class AppearancePreferencesTest {
    @Test fun themePersistsAcrossSettingsRecreation() {
        val app = RuntimeEnvironment.getApplication()
        val first = HamonPreferences(app)
        first.setThemeMode(ThemeMode.LIGHT)
        first.setThemeAccent(ThemeAccent.VIOLET)
        val restored = HamonPreferences(app)
        assertEquals(ThemeMode.LIGHT, restored.themeMode.value)
        assertEquals(ThemeAccent.VIOLET, restored.themeAccent.value)
    }
}
