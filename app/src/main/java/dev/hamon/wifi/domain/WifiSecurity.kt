package dev.hamon.wifi.domain

enum class WifiSecurity(val label: String) {
    WPA3_PERSONAL("WPA3-Personal"), WPA2_WPA3_PERSONAL("WPA2/WPA3-Personal"),
    WPA3_ENTERPRISE("WPA3-Enterprise"), WPA2_ENTERPRISE("WPA2-Enterprise"),
    WPA2_PERSONAL("WPA2-Personal"), WPA_PERSONAL("WPA-Personal"),
    WPA_ENTERPRISE("WPA-Enterprise"), OWE("OWE 增强开放"),
    OWE_TRANSITION("OWE/Open 过渡"), OPEN("Open 开放"), WEP("WEP"), UNKNOWN("未知加密")
}

/** Parse bracketed capability groups conservatively; unknown secure AKMs never become Open. */
object WifiSecurityParser {
    fun parse(capabilities: String?): WifiSecurity {
        val text = capabilities?.uppercase(java.util.Locale.ROOT)?.trim().orEmpty()
        if (text.isEmpty()) return WifiSecurity.UNKNOWN
        val groups = Regex("\\[([^]]*)]").findAll(text).map { it.groupValues[1] }.toList()
        if (groups.isEmpty()) return WifiSecurity.UNKNOWN
        val sae = Regex("(^|[^A-Z0-9])(?:FT/)?SAE([^A-Z0-9]|$)").containsMatchIn(text)
        val psk = "PSK" in text
        return when {
            "OWE_TRANSITION" in text -> WifiSecurity.OWE_TRANSITION
            "OWE" in text -> WifiSecurity.OWE
            sae && psk -> WifiSecurity.WPA2_WPA3_PERSONAL
            sae -> WifiSecurity.WPA3_PERSONAL
            "SUITE_B_192" in text || "EAP_SUITE_B" in text ||
                ("WPA3" in text && "EAP" in text) -> WifiSecurity.WPA3_ENTERPRISE
            "EAP" in text && ("RSN" in text || "WPA2" in text) -> WifiSecurity.WPA2_ENTERPRISE
            psk && ("RSN" in text || "WPA2" in text) -> WifiSecurity.WPA2_PERSONAL
            "EAP" in text && "WPA" in text -> WifiSecurity.WPA_ENTERPRISE
            psk && "WPA" in text -> WifiSecurity.WPA_PERSONAL
            "WEP" in text -> WifiSecurity.WEP
            groups.all { it in setOf("ESS", "IBSS", "WPS", "WPS-PBC", "WPS-PIN", "UTF-8") } ->
                WifiSecurity.OPEN
            else -> WifiSecurity.UNKNOWN
        }
    }
}
