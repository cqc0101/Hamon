package dev.hamon.wifi.ui

import dev.hamon.wifi.domain.WifiBand
import dev.hamon.wifi.domain.WifiNetworkInfo

enum class BandFilter(val label: String, val band: WifiBand?) {
    ALL("全部", null), GHZ_2_4("2.4 GHz", WifiBand.GHZ_2_4),
    GHZ_5("5 GHz", WifiBand.GHZ_5), GHZ_6("6 GHz", WifiBand.GHZ_6)
}
enum class NetworkSort(val label: String) { RSSI("信号强度 ↓"), CHANNEL("信道号 ↑") }
enum class MainDestination { ACCESS_POINTS, SPECTRUM, ANALYSIS, SETTINGS }

fun presentNetworks(
    networks: List<WifiNetworkInfo>, bandFilter: BandFilter, query: String, sort: NetworkSort
): List<WifiNetworkInfo> {
    val keyword = query.trim()
    val filtered = networks.filter { network ->
        (bandFilter.band == null || network.band == bandFilter.band) &&
            (keyword.isEmpty() || network.displaySsid.contains(keyword, ignoreCase = true) ||
                network.bssid.contains(keyword, ignoreCase = true))
    }
    val comparator = when (sort) {
        NetworkSort.RSSI -> compareByDescending<WifiNetworkInfo> { it.rssiDbm }
            .thenBy { it.primaryFrequencyMhz }.thenBy { it.bssid }
        NetworkSort.CHANNEL -> compareBy<WifiNetworkInfo> { it.channel ?: Int.MAX_VALUE }
            .thenBy { it.primaryFrequencyMhz }.thenByDescending { it.rssiDbm }.thenBy { it.bssid }
    }
    return filtered.sortedWith(comparator)
}

/** Four explicit levels, separate from the stable AP colors used by the spectrum. */
enum class SignalTier(val bars: Int, val description: String) {
    STRONG(4, "强"), GOOD(3, "良好"), FAIR(2, "较弱"), WEAK(1, "弱")
}
fun signalTier(rssiDbm: Int): SignalTier = when {
    rssiDbm >= -55 -> SignalTier.STRONG
    rssiDbm >= -67 -> SignalTier.GOOD
    rssiDbm >= -80 -> SignalTier.FAIR
    else -> SignalTier.WEAK
}
