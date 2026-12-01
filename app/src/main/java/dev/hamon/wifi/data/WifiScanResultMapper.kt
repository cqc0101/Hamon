package dev.hamon.wifi.data

import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import dev.hamon.wifi.domain.ChannelBandwidth
import dev.hamon.wifi.domain.SsidVisibility
import dev.hamon.wifi.domain.WifiBand
import dev.hamon.wifi.domain.WifiFrequencyUtils
import dev.hamon.wifi.domain.WifiNetworkInfo
import dev.hamon.wifi.domain.WifiProtocol
import dev.hamon.wifi.domain.WifiSecurityParser
import java.time.Instant

object WifiScanResultMapper {
    @Suppress("DEPRECATION")
    fun fromScanResult(
        result: ScanResult,
        now: Instant = Instant.now(),
        elapsedRealtimeMicros: Long = SystemClock.elapsedRealtimeNanos() / 1000
    ): WifiNetworkInfo {
        // SSID remains the backward-compatible decoded representation on API 26..35.
        val rawSsid = result.SSID
        val visibility = when {
            rawSsid == null || rawSsid == WifiManager.UNKNOWN_SSID -> SsidVisibility.UNAVAILABLE
            rawSsid.isEmpty() || rawSsid.all { it == '\u0000' } -> SsidVisibility.HIDDEN
            else -> SsidVisibility.VISIBLE
        }
        val timestamp = result.timestamp.takeIf { it > 0 && it <= elapsedRealtimeMicros }
        val updated = timestamp?.let { now.minusMillis((elapsedRealtimeMicros - it) / 1000) }
        return WifiNetworkInfo(
            ssid = rawSsid.takeIf { visibility == SsidVisibility.VISIBLE },
            ssidVisibility = visibility,
            bssid = result.BSSID.orEmpty(),
            rssiDbm = result.level,
            primaryFrequencyMhz = result.frequency,
            bandwidth = bandwidth(result.channelWidth),
            centerFrequency0Mhz = result.centerFreq0.takeIf { it > 0 },
            centerFrequency1Mhz = result.centerFreq1.takeIf { it > 0 },
            protocol = protocol(result),
            security = WifiSecurityParser.parse(result.capabilities),
            capabilities = result.capabilities.orEmpty(),
            lastSeenElapsedRealtimeMicros = timestamp,
            lastUpdatedAt = updated
        )
    }

    private fun bandwidth(value: Int): ChannelBandwidth = when (value) {
        ScanResult.CHANNEL_WIDTH_20MHZ -> ChannelBandwidth.MHZ_20
        ScanResult.CHANNEL_WIDTH_40MHZ -> ChannelBandwidth.MHZ_40
        ScanResult.CHANNEL_WIDTH_80MHZ -> ChannelBandwidth.MHZ_80
        ScanResult.CHANNEL_WIDTH_160MHZ -> ChannelBandwidth.MHZ_160
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> ChannelBandwidth.MHZ_80_PLUS_80
        ScanResult.CHANNEL_WIDTH_320MHZ -> ChannelBandwidth.MHZ_320
        else -> ChannelBandwidth.UNKNOWN
    }

    private fun protocol(result: ScanResult): WifiProtocol {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return WifiProtocol.UNKNOWN
        return when (result.wifiStandard) {
            ScanResult.WIFI_STANDARD_LEGACY -> WifiProtocol.LEGACY
            ScanResult.WIFI_STANDARD_11N -> WifiProtocol.WIFI_4
            ScanResult.WIFI_STANDARD_11AC -> WifiProtocol.WIFI_5
            ScanResult.WIFI_STANDARD_11AX -> if (
                WifiFrequencyUtils.bandOf(result.frequency) == WifiBand.GHZ_6
            ) WifiProtocol.WIFI_6E else WifiProtocol.WIFI_6
            ScanResult.WIFI_STANDARD_11AD -> WifiProtocol.WIGIG
            ScanResult.WIFI_STANDARD_11BE -> WifiProtocol.WIFI_7
            else -> WifiProtocol.UNKNOWN
        }
    }
}
