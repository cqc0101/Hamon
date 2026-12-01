package dev.hamon.wifi.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class HamonPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("hamon_settings", Context.MODE_PRIVATE)
    private val mutableRoot = MutableStateFlow(preferences.getBoolean("root_mode", false))
    val rootMode = mutableRoot.asStateFlow()
    fun setRootMode(enabled: Boolean) {
        preferences.edit().putBoolean("root_mode", enabled).apply()
        mutableRoot.value = enabled
    }
}
