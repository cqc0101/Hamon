package dev.hamon.wifi.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiSecurityParserTest {
    @Test fun personalAndTransitionModes() {
        assertEquals(WifiSecurity.WPA3_PERSONAL, WifiSecurityParser.parse("[RSN-SAE-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA2_WPA3_PERSONAL,
            WifiSecurityParser.parse("[RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA2_PERSONAL, WifiSecurityParser.parse("[WPA2-PSK-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA_PERSONAL, WifiSecurityParser.parse("[WPA-PSK-TKIP][ESS]"))
    }

    @Test fun enterpriseOweAndOpen() {
        assertEquals(WifiSecurity.WPA3_ENTERPRISE,
            WifiSecurityParser.parse("[RSN-EAP_SUITE_B_192-GCMP-256][ESS]"))
        assertEquals(WifiSecurity.WPA2_ENTERPRISE, WifiSecurityParser.parse("[RSN-EAP-CCMP][ESS]"))
        assertEquals(WifiSecurity.OWE, WifiSecurityParser.parse("[RSN-OWE-CCMP][ESS]"))
        assertEquals(WifiSecurity.OWE_TRANSITION, WifiSecurityParser.parse("[OWE_TRANSITION][ESS]"))
        assertEquals(WifiSecurity.OPEN, WifiSecurityParser.parse("[ESS][WPS]"))
        assertEquals(WifiSecurity.WEP, WifiSecurityParser.parse("[WEP][ESS]"))
    }

    @Test fun missingAndUnknownSecurityNeverBecomeOpen() {
        listOf(null, "", "garbage", "[RSN-DPP-CCMP][ESS]", "[WAPI-PSK-SMS4][ESS]").forEach {
            assertEquals(WifiSecurity.UNKNOWN, WifiSecurityParser.parse(it))
        }
    }
}
