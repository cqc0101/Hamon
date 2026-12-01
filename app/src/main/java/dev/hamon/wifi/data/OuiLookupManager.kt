package dev.hamon.wifi.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Reader
import java.util.Locale

data class OuiLoadState(val loaded: Boolean = false, val entries: Int = 0, val error: String? = null)

class OuiLookupManager(context: Context) {
    private val app = context.applicationContext
    private val mutex = Mutex()
    @Volatile private var vendors: Map<String, String> = emptyMap()
    private val mutableState = MutableStateFlow(OuiLoadState())
    val state = mutableState.asStateFlow()

    suspend fun load() = mutex.withLock {
        if (mutableState.value.loaded) return@withLock
        try {
            val table = withContext(Dispatchers.IO) { app.assets.open("oui.csv").bufferedReader().use(::parse) }
            vendors = table
            mutableState.value = OuiLoadState(true, table.size)
        } catch (exception: java.io.IOException) {
            mutableState.value = OuiLoadState(error = "离线厂商库加载失败")
        }
    }

    fun lookup(bssid: String): String = lookupIn(vendors, bssid)

    companion object {
        fun parse(reader: Reader): Map<String, String> = buildMap {
            reader.buffered().forEachLine { line ->
                val prefix = line.substringBefore(',').trim().removePrefix("\uFEFF").uppercase(Locale.ROOT)
                val vendor = line.substringAfter(',', "").trim().trim('"')
                if (prefix.matches(Regex("[0-9A-F]{6}")) && vendor.isNotBlank()) put(prefix, vendor)
            }
        }

        fun lookupIn(table: Map<String, String>, bssid: String): String {
            val hex = bssid.replace(Regex("[:.\\-]"), "").uppercase(Locale.ROOT)
            if (!hex.matches(Regex("[0-9A-F]{12}"))) return "未知厂商"
            val first = hex.take(2).toInt(16)
            if (first and 1 != 0) return "组播地址"
            if (first and 2 != 0) return "本地管理地址"
            return table[hex.take(6)] ?: "未知厂商"
        }
    }
}
