package dev.hamon.wifi.data

import android.os.SystemClock
import dev.hamon.wifi.domain.*
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class RootCommandResult(val exitCode: Int, val output: String)
fun interface RootCommandRunner { suspend fun run(command: String, timeoutMillis: Long): RootCommandResult }

class SuCommandRunner : RootCommandRunner {
    override suspend fun run(command: String, timeoutMillis: Long): RootCommandResult = withContext(Dispatchers.IO) {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        try {
            coroutineScope {
                val reader = async(Dispatchers.IO) {
                    val output = ByteArrayOutputStream()
                    process.inputStream.use { stream ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > 2 * 1024 * 1024) {
                                process.destroyForcibly()
                                throw java.io.IOException("Root output exceeded limit")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                    output.toString("UTF-8")
                }
                try {
                    val completed = runInterruptible { process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS) }
                    if (!completed) throw java.io.IOException("Root command timed out")
                    RootCommandResult(process.exitValue(), reader.await())
                } finally {
                    process.destroyForcibly()
                    process.inputStream.close()
                }
            }
        } finally { process.destroyForcibly() }
    }
}

class RootWifiScanner(private val runner: RootCommandRunner = SuCommandRunner()) {
    suspend fun hasRoot(): Boolean = try {
        val result = runner.run("id", 10_000)
        result.exitCode == 0 && Regex("(?:^|\\s)uid=0(?:\\(|\\s|$)").containsMatchIn(result.output)
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { false }

    suspend fun scan(): List<WifiNetworkInfo> {
        val interfaces = runner.run("iw dev", 5_000)
        check(interfaces.exitCode == 0) { "iw 不可用" }
        val names = Regex("(?m)^\\s*Interface ([A-Za-z0-9_.:-]{1,32})\\s*$")
            .findAll(interfaces.output).map { it.groupValues[1] }.toList()
        val name = names.firstOrNull { it == "wlan0" } ?: names.firstOrNull() ?: error("没有可扫描的无线接口")
        // Interface is accepted only from the strict token regex above; no user-supplied shell text.
        val result = runner.run("iw dev $name scan", 18_000)
        check(result.exitCode == 0) { "驱动拒绝主动扫描" }
        val parsed = IwScanParser.parse(result.output, Instant.now(), SystemClock.elapsedRealtimeNanos() / 1000)
        check(result.output.isBlank() || parsed.isNotEmpty()) { "无法识别 iw 输出" }
        return parsed
    }
}

object IwScanParser {
    fun parse(text: String, now: Instant, elapsedMicros: Long): List<WifiNetworkInfo> {
        val header = Regex("(?m)^BSS ([0-9a-fA-F:]{17})(?:\\([^\\n]*\\))?[^\\n]*$")
        val headers = header.findAll(text).toList()
        return headers.mapIndexedNotNull { index, match ->
            val body = text.substring(match.range.last + 1, headers.getOrNull(index + 1)?.range?.first ?: text.length)
            parseBss(match.groupValues[1], body, now, elapsedMicros)
        }.distinctBy { it.bssid }
    }

    private fun parseBss(bssid: String, body: String, now: Instant, elapsedMicros: Long): WifiNetworkInfo? {
        fun value(pattern: String): String? = Regex(pattern, RegexOption.MULTILINE).find(body)?.groupValues?.get(1)
        val frequency = value("^\\s*freq: (\\d+)")?.toIntOrNull() ?: return null
        val band = WifiFrequencyUtils.bandOf(frequency) ?: return null
        val rssi = value("^\\s*signal: (-?\\d+(?:\\.\\d+)?) dBm")?.toDoubleOrNull()?.roundToInt() ?: return null
        if (rssi !in -127..0) return null
        val rawSsid = value("^\\s*SSID:[ \\t]?(.*)$") ?: ""
        val ssid = decodeSsid(rawSsid)
        val protocol = when {
            "EHT capabilities:" in body || "EHT operation:" in body -> WifiProtocol.WIFI_7
            "HE capabilities:" in body || "HE operation:" in body -> if (band == WifiBand.GHZ_6) WifiProtocol.WIFI_6E else WifiProtocol.WIFI_6
            "VHT capabilities:" in body || "VHT operation:" in body -> WifiProtocol.WIFI_5
            "HT capabilities:" in body || "HT operation:" in body -> WifiProtocol.WIFI_4
            else -> WifiProtocol.UNKNOWN
        }
        var width = ChannelBandwidth.MHZ_20
        var center0: Int? = null
        var center1: Int? = null
        var section = ""
        var zeroBasedSegments = false
        body.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed in listOf("HT operation:", "VHT operation:", "HE operation:", "EHT operation:")) section = trimmed
            if (section == "HT operation:") {
                if ("secondary channel offset: above" in trimmed) { width = ChannelBandwidth.MHZ_40; center0 = frequency + 10 }
                if ("secondary channel offset: below" in trimmed) { width = ChannelBandwidth.MHZ_40; center0 = frequency - 10 }
            }
            if ("channel width:" in trimmed) {
                val mhz = Regex("\\((20|40|80|160|320) MHz\\)").find(trimmed)?.groupValues?.get(1)?.toInt()
                width = when {
                    "80+80" in trimmed || "80 + 80" in trimmed -> ChannelBandwidth.MHZ_80_PLUS_80
                    mhz != null -> when (mhz) {
                        20 -> ChannelBandwidth.MHZ_20; 40 -> ChannelBandwidth.MHZ_40
                        80 -> ChannelBandwidth.MHZ_80; 160 -> ChannelBandwidth.MHZ_160
                        else -> ChannelBandwidth.MHZ_320
                    }
                    else -> ChannelBandwidth.UNKNOWN
                }
                center0 = null; center1 = null
            }
            val segment = Regex("center freq(?:uency)? segment ([012]): (\\d+)").find(trimmed)
            if (segment != null) {
                val channel = segment.groupValues[2].toInt()
                val center = if (channel == 0) null else WifiFrequencyUtils.channelToFrequencyMhz(channel, band)
                val number = segment.groupValues[1].toInt()
                // iw VHT names the segments 1/2; HE/EHT builds may use 0/1.
                if (number == 0) zeroBasedSegments = true
                if (number == 0 || (number == 1 && !zeroBasedSegments)) center0 = center else center1 = center
            }
        }
        if (width == ChannelBandwidth.MHZ_80 && center0 != null && center1 != null) {
            val delta = kotlin.math.abs(center0!! - center1!!)
            if (delta == 40) { width = ChannelBandwidth.MHZ_160; center0 = center1; center1 = null }
            else if (delta > 80) width = ChannelBandwidth.MHZ_80_PLUS_80
        }
        val upper = body.uppercase(java.util.Locale.ROOT)
        val auth = body.lineSequence().filter { "Authentication suites:" in it }.joinToString(" ").uppercase(java.util.Locale.ROOT)
        val security = when {
            "SAE" in auth && "PSK" in auth -> WifiSecurity.WPA2_WPA3_PERSONAL
            "SAE" in auth -> WifiSecurity.WPA3_PERSONAL
            "OWE" in auth -> WifiSecurity.OWE
            "SUITE-B" in auth || "SUITE_B" in auth -> WifiSecurity.WPA3_ENTERPRISE
            "802.1X" in auth || "EAP" in auth -> WifiSecurity.WPA2_ENTERPRISE
            "PSK" in auth -> if ("RSN:" in upper) WifiSecurity.WPA2_PERSONAL else WifiSecurity.WPA_PERSONAL
            "RSN:" in upper || "WPA:" in upper || Regex("(?m)^\\s*capability:.*Privacy").containsMatchIn(body) -> WifiSecurity.UNKNOWN
            else -> WifiSecurity.OPEN
        }
        val age = value("^\\s*last seen: (\\d+) ms ago")?.toLongOrNull()
        val timestamp = age?.let { (elapsedMicros - it.coerceAtMost(Long.MAX_VALUE / 1000) * 1000).takeIf { value -> value > 0 } }
        return WifiNetworkInfo(ssid.takeIf { it.isNotEmpty() }, if (ssid.isEmpty()) SsidVisibility.HIDDEN else SsidVisibility.VISIBLE,
            bssid.lowercase(java.util.Locale.ROOT), rssi, frequency, width, center0, center1, protocol, security,
            body.take(4096), timestamp, timestamp?.let { now.minusMillis(requireNotNull(age)) })
    }

    fun decodeSsid(value: String): String {
        val bytes = ByteArrayOutputStream()
        var index = 0
        while (index < value.length) {
            if (value[index] == '\\' && index + 3 < value.length && value[index + 1] == 'x') {
                val number = value.substring(index + 2, index + 4).toIntOrNull(16)
                if (number != null) { bytes.write(number); index += 4; continue }
            }
            if (value[index] == '\\' && index + 1 < value.length && value[index + 1] == '\\') {
                bytes.write('\\'.code); index += 2; continue
            }
            val codePoint = value.codePointAt(index)
            bytes.write(String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8))
            index += Character.charCount(codePoint)
        }
        return bytes.toString("UTF-8").trimEnd('\u0000')
    }
}
