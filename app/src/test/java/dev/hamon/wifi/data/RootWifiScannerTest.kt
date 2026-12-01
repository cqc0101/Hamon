package dev.hamon.wifi.data

import dev.hamon.wifi.domain.*
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RootWifiScannerTest {
    private val output = """
        BSS 00:11:22:33:44:55(on wlan0)
            freq: 5180
            signal: -45.50 dBm
            last seen: 250 ms ago
            SSID: Lab\x20WiFi
            VHT operation:
                * channel width: 1 (80 MHz)
                * center freq segment 1: 42
                * center freq segment 2: 0
            RSN:
                * Authentication suites: PSK SAE
        BSS 00:11:22:33:44:66(on wlan0)
            freq: 5975
            signal: -66.00 dBm
            SSID:
            HE capabilities:
    """.trimIndent()
    @Test fun parsesBssBlocksStandardsHiddenSsidAndRealObservationTime() {
        val now = Instant.parse("2026-12-01T00:00:00Z")
        val networks = IwScanParser.parse(output, now, 2_000_000)
        assertEquals(2, networks.size)
        assertEquals("Lab WiFi", networks[0].ssid)
        assertEquals(ChannelBandwidth.MHZ_80, networks[0].bandwidth)
        assertEquals(5210, networks[0].centerFrequency0Mhz)
        assertEquals(WifiSecurity.WPA2_WPA3_PERSONAL, networks[0].security)
        assertEquals(now.minusMillis(250), networks[0].lastUpdatedAt)
        assertTrue(networks[1].isHidden)
        assertEquals(WifiProtocol.WIFI_6E, networks[1].protocol)
        assertNull(networks[1].lastUpdatedAt)
    }
    @Test fun deniesRootAndRejectsShellInterfaceInjection() = runBlocking {
        assertFalse(RootWifiScanner(RootCommandRunner { _, _ -> RootCommandResult(1, "denied") }).hasRoot())
        val calls = mutableListOf<String>()
        val scanner = RootWifiScanner(RootCommandRunner { command, _ ->
            calls += command
            RootCommandResult(0, "Interface wlan0;touch /bad")
        })
        assertTrue(runCatching { scanner.scan() }.isFailure)
        assertEquals(listOf("iw dev"), calls)
    }
    @Test fun utf8EscapesDecodeAndMalformedBlocksAreIgnored() {
        assertEquals("测试", IwScanParser.decodeSsid("\\xe6\\xb5\\x8b\\xe8\\xaf\\x95"))
        assertTrue(IwScanParser.parse("BSS 00:11:22:33:44:55\n SSID: invalid", Instant.EPOCH, 1_000).isEmpty())
    }
}
