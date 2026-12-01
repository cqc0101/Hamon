package dev.hamon.wifi.domain

import kotlin.math.exp
import kotlin.math.pow

data class ChannelPlan(val primary: Int, val centerMhz: Int, val widthMhz: Int, val dfs: Boolean) {
    val range get() = WifiFrequencyUtils.bandwidthEdges(centerMhz, widthMhz)
}
data class ChannelAssessment(val plan: ChannelPlan, val load: Double, val congestion: Int, val overlappingAps: Int)
data class ChannelAnalysis(
    val candidates: List<ChannelAssessment>, val samples: Int, val freshSamples: Int,
    val unknownWidthSamples: Int, val ignoredStale: Int
) {
    val recommendations: List<ChannelAssessment> get() = if (freshSamples > 0 && samples == freshSamples && unknownWidthSamples == 0) candidates.take(3) else emptyList()
}

/** Relative spectral-overlap estimate. No claims about measured airtime, noise or throughput. */
object ChannelAnalyzer {
    fun plans(band: WifiBand, widthMhz: Int, includeDfs: Boolean = false): List<ChannelPlan> {
        val groups: List<List<Int>> = when (band) {
            WifiBand.GHZ_2_4 -> if (widthMhz == 20) listOf(listOf(1), listOf(6), listOf(11)) else emptyList()
            WifiBand.GHZ_5 -> {
                val blocks = listOf((36..64 step 4).toList(), (100..128 step 4).toList(),
                    (132..144 step 4).toList(), (149..165 step 4).toList())
                if (widthMhz !in listOf(20, 40, 80, 160)) emptyList() else
                    blocks.flatMap { block -> block.chunked(widthMhz / 20).filter { it.size == widthMhz / 20 } }
            }
            WifiBand.GHZ_6 -> {
                if (widthMhz == 320) (31..191 step 32).map { center -> (center - 30..center + 30 step 4).toList() }
                else if (widthMhz in listOf(20, 40, 80, 160)) (1..233 step 4).toList()
                    .chunked(widthMhz / 20).filter { it.size == widthMhz / 20 }
                else emptyList()
            }
        }
        return groups.map { primaries ->
            val center = (WifiFrequencyUtils.channelToFrequencyMhz(primaries.first(), band)!! +
                WifiFrequencyUtils.channelToFrequencyMhz(primaries.last(), band)!!) / 2
            val primary = if (band == WifiBand.GHZ_6) primaries.firstOrNull { (it - 5) % 16 == 0 } ?: primaries.first()
                else primaries.first()
            ChannelPlan(primary, center, widthMhz, band == WifiBand.GHZ_5 && primaries.any { it in 52..144 })
        }.filter { includeDfs || !it.dfs }
    }

    fun analyze(
        networks: List<WifiNetworkInfo>, band: WifiBand, widthMhz: Int, nowElapsedMicros: Long,
        excludedBssids: Set<String> = emptySet(), includeDfs: Boolean = false
    ): ChannelAnalysis {
        val relevant = networks.distinctBy { it.bssid.lowercase(java.util.Locale.ROOT) }.filter {
            it.band == band && excludedBssids.none { bssid -> bssid.equals(it.bssid, true) }
        }
        val usable = relevant.filter { val age = it.ageMillis(nowElapsedMicros); age == null || age <= 120_000 }
        val fresh = usable.count { it.ageMillis(nowElapsedMicros) != null }
        val unknown = usable.count { it.frequencyRanges.isEmpty() }
        val assessments = plans(band, widthMhz, includeDfs).map { plan ->
            var load = 0.0
            var overlaps = 0
            usable.forEach { network ->
                // A missing wide center cannot be reconstructed. Primary 20 MHz is only a lower bound.
                val ranges = network.frequencyRanges.ifEmpty { listOf(WifiFrequencyUtils.bandwidthEdges(network.primaryFrequencyMhz, 20)) }
                val overlapMhz = ranges.sumOf { range ->
                    (minOf(range.upperMhz, plan.range.upperMhz) - maxOf(range.lowerMhz, plan.range.lowerMhz)).coerceAtLeast(0.0)
                }.coerceAtMost(widthMhz.toDouble())
                if (overlapMhz > 0) {
                    overlaps++
                    load += 10.0.pow((network.rssiDbm.coerceIn(-120, 0) + 65) / 10.0) * overlapMhz / widthMhz
                }
            }
            ChannelAssessment(plan, load, (100 * (1 - exp(-load / 3))).toInt().coerceIn(0, 100), overlaps)
        }.sortedWith(compareBy<ChannelAssessment> { it.load }.thenBy { it.plan.dfs }
            .thenBy { if (band == WifiBand.GHZ_6 && (it.plan.primary - 5) % 16 != 0) 1 else 0 }.thenBy { it.plan.primary })
        // Incomplete channel geometry is scored conservatively but cannot support a "best" claim.
        return ChannelAnalysis(assessments, usable.size, fresh, unknown, relevant.size - usable.size)
    }
}
