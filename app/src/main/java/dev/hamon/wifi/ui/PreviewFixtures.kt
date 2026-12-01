package dev.hamon.wifi.ui

import dev.hamon.wifi.data.PermissionStatus
import dev.hamon.wifi.data.ResultsOrigin
import dev.hamon.wifi.data.ScanPhase
import dev.hamon.wifi.data.WifiAccessState
import dev.hamon.wifi.data.WifiScannerState
import dev.hamon.wifi.domain.ChannelBandwidth
import dev.hamon.wifi.domain.SsidVisibility
import dev.hamon.wifi.domain.WifiNetworkInfo
import dev.hamon.wifi.domain.WifiProtocol
import dev.hamon.wifi.domain.WifiSecurity
import java.time.Instant

/** Deterministic, synthetic, locally constructed data. Never supplied to the live Activity. */
object PreviewFixtures {
    const val CONNECTED_BSSID = "A2:10:20:30:40:01"
    val networks: List<WifiNetworkInfo> = listOf(
        network("Hamon Studio", CONNECTED_BSSID, -43, 5745, ChannelBandwidth.MHZ_80, 5775, WifiProtocol.WIFI_7),
        network("Studio · IoT", "A2:10:20:30:40:02", -52, 2412, ChannelBandwidth.MHZ_20, null, WifiProtocol.WIFI_6),
        network("North Loft", "A2:10:20:30:40:03", -64, 2437, ChannelBandwidth.MHZ_40, 2447, WifiProtocol.WIFI_4),
        network("Guest / 访客网络", "A2:10:20:30:40:04", -73, 2462, ChannelBandwidth.MHZ_20, null, WifiProtocol.WIFI_6,
            WifiSecurity.OWE),
        network("", "A2:10:20:30:40:05", -86, 2472, ChannelBandwidth.MHZ_20, null, WifiProtocol.WIFI_4),
        network("Lab 5G", "A2:10:20:30:40:06", -58, 5180, ChannelBandwidth.MHZ_80, 5210, WifiProtocol.WIFI_6),
        network("West Office", "A2:10:20:30:40:07", -68, 5500, ChannelBandwidth.MHZ_160, 5570, WifiProtocol.WIFI_5),
        network("Hamon · 6E", "A2:10:20:30:40:08", -61, 5975, ChannelBandwidth.MHZ_80, 5985, WifiProtocol.WIFI_6E)
    )
    val scannerState = WifiScannerState(
        access = WifiAccessState(true, PermissionStatus.GRANTED, PermissionStatus.GRANTED, true, true),
        phase = ScanPhase.RESULTS,
        networks = networks,
        resultsOrigin = ResultsOrigin.SYSTEM_UPDATED,
        lastResultsReceivedAt = Instant.parse("2026-12-01T06:00:00Z"),
        lastSystemUpdateAt = Instant.parse("2026-12-01T06:00:00Z")
    )

    private fun network(
        ssid: String, bssid: String, rssi: Int, frequency: Int, width: ChannelBandwidth,
        center: Int?, protocol: WifiProtocol, security: WifiSecurity = WifiSecurity.WPA2_WPA3_PERSONAL
    ) = WifiNetworkInfo(
        ssid = ssid.takeIf { it.isNotEmpty() },
        ssidVisibility = if (ssid.isEmpty()) SsidVisibility.HIDDEN else SsidVisibility.VISIBLE,
        bssid = bssid, rssiDbm = rssi, primaryFrequencyMhz = frequency,
        bandwidth = width, centerFrequency0Mhz = center, centerFrequency1Mhz = null,
        protocol = protocol, security = security, capabilities = "[RSN-PSK+SAE-CCMP][ESS]",
        lastSeenElapsedRealtimeMicros = 1_000_000,
        lastUpdatedAt = Instant.parse("2026-12-01T06:00:00Z")
    )
}
