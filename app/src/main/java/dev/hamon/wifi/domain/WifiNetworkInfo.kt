package dev.hamon.wifi.domain

import java.time.Instant

enum class SsidVisibility { VISIBLE, HIDDEN, UNAVAILABLE }
enum class WifiProtocol(val label: String) {
    LEGACY("802.11a/b/g"), WIFI_4("Wi-Fi 4"), WIFI_5("Wi-Fi 5"),
    WIFI_6("Wi-Fi 6"), WIFI_6E("Wi-Fi 6E"), WIFI_7("Wi-Fi 7"),
    WIGIG("802.11ad / WiGig"), UNKNOWN("未知协议")
}

/** Immutable snapshot of one BSSID; SSIDs are not unique identifiers. */
data class WifiNetworkInfo(
    val ssid: String?,
    val ssidVisibility: SsidVisibility,
    val bssid: String,
    val rssiDbm: Int,
    /** Center of the PRIMARY 20 MHz channel, not the wide channel center. */
    val primaryFrequencyMhz: Int,
    val bandwidth: ChannelBandwidth,
    val centerFrequency0Mhz: Int?,
    val centerFrequency1Mhz: Int?,
    val protocol: WifiProtocol,
    val security: WifiSecurity,
    val capabilities: String,
    /** ScanResult.timestamp: microseconds since boot, not Unix wall time. */
    val lastSeenElapsedRealtimeMicros: Long?,
    /** Approximate wall time reconstructed from monotonic age; null if unavailable. */
    val lastUpdatedAt: Instant?
) {
    val isHidden: Boolean get() = ssidVisibility == SsidVisibility.HIDDEN
    val displaySsid: String get() = when (ssidVisibility) {
        SsidVisibility.HIDDEN -> "隐藏网络"
        SsidVisibility.UNAVAILABLE -> "SSID 不可用"
        SsidVisibility.VISIBLE -> ssid.orEmpty()
    }
    val band: WifiBand? get() = WifiFrequencyUtils.bandOf(primaryFrequencyMhz)
    val channel: Int? get() = WifiFrequencyUtils.frequencyToChannel(primaryFrequencyMhz)
    val isPsc: Boolean get() = WifiFrequencyUtils.is6GhzPsc(primaryFrequencyMhz)
    val frequencyRanges: List<FrequencyRange> get() = WifiFrequencyUtils.channelRanges(
        primaryFrequencyMhz, bandwidth, centerFrequency0Mhz, centerFrequency1Mhz
    )

    fun ageMillis(nowElapsedRealtimeMicros: Long): Long? = lastSeenElapsedRealtimeMicros
        ?.takeIf { it > 0 && it <= nowElapsedRealtimeMicros }
        ?.let { (nowElapsedRealtimeMicros - it) / 1000 }
}
