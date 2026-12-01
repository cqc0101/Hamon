package dev.hamon.wifi.domain

enum class WifiBand(val label: String) {
    GHZ_2_4("2.4 GHz"), GHZ_5("5 GHz"), GHZ_6("6 GHz")
}

enum class ChannelBandwidth(val label: String, val occupiedMhz: Int?) {
    MHZ_20("20 MHz", 20), MHZ_40("40 MHz", 40), MHZ_80("80 MHz", 80),
    MHZ_160("160 MHz", 160), MHZ_320("320 MHz", 320),
    MHZ_80_PLUS_80("80+80 MHz", 160), UNKNOWN("未知带宽", null)
}

data class FrequencyRange(val lowerMhz: Double, val upperMhz: Double) {
    init { require(lowerMhz < upperMhz) }
    fun overlaps(other: FrequencyRange): Boolean =
        lowerMhz < other.upperMhz && other.lowerMhz < upperMhz
}

/**
 * IEEE 802.11 channel-number mathematics, independent of Android and regional authorization.
 * A grid channel index is not necessarily a legal primary 20 MHz channel.
 * 5 GHz includes the separate 4.9 GHz public-safety numbering (182..196).
 */
object WifiFrequencyUtils {
    fun channelToFrequencyMhz(channel: Int, band: WifiBand): Int? = when (band) {
        WifiBand.GHZ_2_4 -> when (channel) {
            in 1..13 -> 2407 + 5 * channel
            14 -> 2484
            else -> null
        }
        WifiBand.GHZ_5 -> when (channel) {
            in 1..179 -> 5000 + 5 * channel
            in 182..196 -> 4000 + 5 * channel
            else -> null
        }
        WifiBand.GHZ_6 -> when (channel) {
            2 -> 5935 // Operating class 136: special 20 MHz channel.
            in 1..233 -> 5950 + 5 * channel
            else -> null
        }
    }

    fun frequencyToChannel(frequencyMhz: Int): Int? {
        if (frequencyMhz == 2484) return 14
        if (frequencyMhz == 5935) return 2
        return when {
            frequencyMhz in 2412..2472 && (frequencyMhz - 2407) % 5 == 0 ->
                (frequencyMhz - 2407) / 5
            frequencyMhz in 4910..4980 && frequencyMhz % 5 == 0 ->
                (frequencyMhz - 4000) / 5
            frequencyMhz in 5005..5895 && frequencyMhz % 5 == 0 ->
                (frequencyMhz - 5000) / 5
            frequencyMhz in 5955..7115 && frequencyMhz % 5 == 0 && frequencyMhz != 5960 ->
                (frequencyMhz - 5950) / 5
            else -> null
        }
    }

    fun bandOf(frequencyMhz: Int): WifiBand? {
        if (frequencyToChannel(frequencyMhz) == null) return null
        return when (frequencyMhz) {
            in 2400..2500 -> WifiBand.GHZ_2_4
            in 4900..5900 -> WifiBand.GHZ_5
            else -> WifiBand.GHZ_6
        }
    }

    /** PSC = 5 + 16n, n = 0..14. A label, not a public-API scan-frequency control. */
    fun is6GhzPsc(frequencyMhz: Int): Boolean {
        if (bandOf(frequencyMhz) != WifiBand.GHZ_6) return false
        val channel = frequencyToChannel(frequencyMhz) ?: return false
        return channel in 5..229 && (channel - 5) % 16 == 0
    }

    fun pscFrequenciesMhz(): List<Int> = (0..14).map { 5950 + 5 * (5 + 16 * it) }

    fun is6GhzPrimary20Mhz(frequencyMhz: Int): Boolean {
        if (bandOf(frequencyMhz) != WifiBand.GHZ_6) return false
        val channel = frequencyToChannel(frequencyMhz) ?: return false
        return frequencyMhz == 5935 || (channel - 1) % 4 == 0
    }

    /** Nominal channel edges, not spectral masks or measured occupied spectrum. */
    fun bandwidthEdges(centerMhz: Int, bandwidthMhz: Int): FrequencyRange {
        require(centerMhz > 0)
        require(bandwidthMhz in setOf(20, 40, 80, 160, 320))
        return FrequencyRange(centerMhz - bandwidthMhz / 2.0, centerMhz + bandwidthMhz / 2.0)
    }

    /**
     * Android frequency is the primary 20 MHz center; centerFreq0/1 describe wide segments.
     * Missing wide centers produce no guessed ranges. 80+80 stays two distinct ranges.
     */
    fun channelRanges(
        primaryFrequencyMhz: Int,
        bandwidth: ChannelBandwidth,
        centerFrequency0Mhz: Int?,
        centerFrequency1Mhz: Int?
    ): List<FrequencyRange> {
        fun validCenter(value: Int?): Int? = value?.takeIf { it > 0 }
        return when (bandwidth) {
            ChannelBandwidth.UNKNOWN -> emptyList()
            ChannelBandwidth.MHZ_20 -> if (primaryFrequencyMhz > 0) {
                listOf(bandwidthEdges(primaryFrequencyMhz, 20))
            } else emptyList()
            ChannelBandwidth.MHZ_80_PLUS_80 -> {
                val first = validCenter(centerFrequency0Mhz) ?: return emptyList()
                val second = validCenter(centerFrequency1Mhz) ?: return emptyList()
                if (kotlin.math.abs(first - second) <= 80) return emptyList()
                listOf(bandwidthEdges(first, 80), bandwidthEdges(second, 80)).sortedBy { it.lowerMhz }
            }
            else -> validCenter(centerFrequency0Mhz)?.let {
                listOf(bandwidthEdges(it, requireNotNull(bandwidth.occupiedMhz)))
            } ?: emptyList()
        }
    }
}
