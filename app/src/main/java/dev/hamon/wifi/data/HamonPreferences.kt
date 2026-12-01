package dev.hamon.wifi.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import dev.hamon.wifi.ui.ThemeMode
import dev.hamon.wifi.ui.ThemeAccent

class HamonPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("hamon_settings", Context.MODE_PRIVATE)
    private val mutableRoot = MutableStateFlow(preferences.getBoolean("root_mode", false))
    val rootMode = mutableRoot.asStateFlow()
    private val mutableThemeMode = MutableStateFlow(ThemeMode.entries.firstOrNull {
        it.name == preferences.getString("theme_mode", "DARK") } ?: ThemeMode.DARK)
    private val mutableAccent = MutableStateFlow(ThemeAccent.entries.firstOrNull {
        it.name == preferences.getString("theme_accent", "ICE") } ?: ThemeAccent.ICE)
    val themeMode = mutableThemeMode.asStateFlow()
    val themeAccent = mutableAccent.asStateFlow()
    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString("theme_mode", mode.name).apply()
        mutableThemeMode.value = mode
    }
    fun setThemeAccent(accent: ThemeAccent) {
        preferences.edit().putString("theme_accent", accent.name).apply()
        mutableAccent.value = accent
    }
    fun setRootMode(enabled: Boolean) {
        preferences.edit().putBoolean("root_mode", enabled).apply()
        mutableRoot.value = enabled
    }
}
