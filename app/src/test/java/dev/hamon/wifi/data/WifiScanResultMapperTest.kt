package dev.hamon.wifi.data

import android.net.wifi.ScanResult
import dev.hamon.wifi.domain.ChannelBandwidth
import dev.hamon.wifi.domain.SsidVisibility
import dev.hamon.wifi.domain.WifiProtocol
import dev.hamon.wifi.domain.WifiSecurity
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class WifiScanResultMapperTest {
    @Suppress("DEPRECATION")
    private fun result(ssid: String = "Hamon Test", frequency: Int = 5955): ScanResult = ScanResult().apply {
        SSID = ssid
        BSSID = "02:00:00:00:00:01"
        level = -63
        this.frequency = frequency
        channelWidth = ScanResult.CHANNEL_WIDTH_80MHZ
        centerFreq0 = 5985
        capabilities = "[RSN-SAE-CCMP][ESS]"
        timestamp = 5_000_000
    }

    @Test fun observationTimeIsNotReceptionTimeAndAx6GhzIs6E() {
        val scan = result()
        ScanResult::class.java.getMethod("setWifiStandard", Int::class.javaPrimitiveType)
            .invoke(scan, ScanResult.WIFI_STANDARD_11AX)
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val mapped = WifiScanResultMapper.fromScanResult(scan, now, 15_000_000)
        assertEquals(now.minusSeconds(10), mapped.lastUpdatedAt)
        assertEquals(10_000L, mapped.ageMillis(15_000_000))
        assertEquals(WifiProtocol.WIFI_6E, mapped.protocol)
        assertEquals(WifiSecurity.WPA3_PERSONAL, mapped.security)
        assertEquals(-63, mapped.rssiDbm)
        assertEquals(ChannelBandwidth.MHZ_80, mapped.bandwidth)
    }

    @Test fun hiddenAndRedactedSsidAreDifferentAndFutureTimestampIsUnknown() {
        val hidden = WifiScanResultMapper.fromScanResult(result(""), elapsedRealtimeMicros = 1_000_000)
        assertTrue(hidden.isHidden)
        assertEquals(SsidVisibility.HIDDEN, hidden.ssidVisibility)
        assertNull(hidden.lastUpdatedAt)
        assertNull(hidden.ageMillis(1_000_000))
        val redacted = WifiScanResultMapper.fromScanResult(result("<unknown ssid>"))
        assertFalse(redacted.isHidden)
        assertEquals(SsidVisibility.UNAVAILABLE, redacted.ssidVisibility)
    }

    @Config(sdk = [26])
    @Test fun oldAndroidDoesNotGuessProtocolFromFrequency() {
        val mapped = WifiScanResultMapper.fromScanResult(result(frequency = 5180))
        assertEquals(WifiProtocol.UNKNOWN, mapped.protocol)
    }

    @Config(sdk = [33])
    @Test fun wifi7And320MhzAreMapped() {
        val scan = result().apply { channelWidth = ScanResult.CHANNEL_WIDTH_320MHZ }
        ScanResult::class.java.getMethod("setWifiStandard", Int::class.javaPrimitiveType)
            .invoke(scan, ScanResult.WIFI_STANDARD_11BE)
        val mapped = WifiScanResultMapper.fromScanResult(scan)
        assertEquals(WifiProtocol.WIFI_7, mapped.protocol)
        assertEquals(ChannelBandwidth.MHZ_320, mapped.bandwidth)
    }
}
