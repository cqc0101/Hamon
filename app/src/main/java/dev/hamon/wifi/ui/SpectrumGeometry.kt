package dev.hamon.wifi.ui

import dev.hamon.wifi.domain.FrequencyRange
import dev.hamon.wifi.domain.WifiBand
import dev.hamon.wifi.domain.WifiFrequencyUtils
import dev.hamon.wifi.domain.WifiNetworkInfo

enum class GraphBand(
    val label: String, val wifiBand: WifiBand, val lowerMhz: Float, val upperMhz: Float,
    val channelRange: IntRange, val ticks: List<Int>, val minimumWidthDp: Int
) {
    GHZ_2_4("2.4 GHz", WifiBand.GHZ_2_4, 2400f, 2496f, 1..14, (1..14).toList(), 420),
    GHZ_5("5 GHz", WifiBand.GHZ_5, 5160f, 5845f, 36..165,
        (36..64 step 4).toList() + (100..144 step 4).toList() + (149..165 step 4).toList(), 800),
    GHZ_6("6 GHz", WifiBand.GHZ_6, 5925f, 7125f, 1..233,
        listOf(2) + (1..233 step 4).toList(), 1380);

    fun frequencyFraction(frequencyMhz: Float): Float = (frequencyMhz - lowerMhz) / (upperMhz - lowerMhz)
    fun tickFrequency(channel: Int): Int = requireNotNull(WifiFrequencyUtils.channelToFrequencyMhz(channel, wifiBand))
}

data class SpectrumEnvelope(val network: WifiNetworkInfo, val range: FrequencyRange, val segmentIndex: Int,
    val primaryOnly: Boolean = false) {
    val key: String get() = "${network.bssid}:$segmentIndex"
    val centerMhz: Float get() = ((range.lowerMhz + range.upperMhz) / 2).toFloat()
}

fun spectrumEnvelopes(networks: List<WifiNetworkInfo>, band: GraphBand): List<SpectrumEnvelope> =
    networks.filter { it.band == band.wifiBand && it.channel in band.channelRange }
        .flatMap { network ->
            val known = network.frequencyRanges
            val ranges = known.ifEmpty { listOf(WifiFrequencyUtils.bandwidthEdges(network.primaryFrequencyMhz, 20)) }
            ranges.mapIndexed { index, range -> SpectrumEnvelope(network, range, index, known.isEmpty()) }
        }

fun rssiFraction(rssiDbm: Int): Float = ((rssiDbm.coerceIn(-100, -30) + 100) / 70f)

data class LabelBounds(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    fun overlaps(other: LabelBounds, gap: Float = 3f): Boolean =
        left < other.right + gap && right + gap > other.left &&
            top < other.bottom + gap && bottom + gap > other.top
}
data class SpectrumLabel(val key: String, val peakX: Float, val peakY: Float, val width: Float, val height: Float)
data class PlacedSpectrumLabel(val label: SpectrumLabel, val bounds: LabelBounds)

/** Greedy placement in caller-supplied priority order; never overlays accepted label rectangles. */
fun placeSpectrumLabels(labels: List<SpectrumLabel>, plot: LabelBounds): List<PlacedSpectrumLabel> {
    val placed = mutableListOf<PlacedSpectrumLabel>()
    labels.forEach { label ->
        if (label.width > plot.width || label.height > plot.height) return@forEach
        val candidates = sequence {
            for (lane in 0..5) {
                for (below in listOf(false, true)) {
                    val y = if (below) label.peakY + 8 + lane * (label.height + 4)
                        else label.peakY - label.height - 5 - lane * (label.height + 4)
                    if (y < plot.top || y + label.height > plot.bottom) continue
                    for (shift in listOf(0f, -.6f, .6f, -1.2f, 1.2f)) {
                        val x = (label.peakX - label.width / 2 + shift * label.width)
                            .coerceIn(plot.left, plot.right - label.width)
                        yield(LabelBounds(x, y, label.width, label.height))
                    }
                }
            }
        }
        val bounds = candidates.firstOrNull { candidate -> placed.none { candidate.overlaps(it.bounds) } }
        if (bounds != null) placed += PlacedSpectrumLabel(label, bounds)
    }
    return placed
}
