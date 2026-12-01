package dev.hamon.wifi.domain

import dev.hamon.wifi.ui.PreviewFixtures
import org.junit.Assert.*
import org.junit.Test

class ChannelAnalyzerTest {
    private val ap = PreviewFixtures.networks[1].copy(lastSeenElapsedRealtimeMicros = 1_000_000)
    @Test fun strongOverlapIsWorseAndAdjacent24ChannelsAreIncluded() {
        val strong = ChannelAnalyzer.analyze(listOf(ap.copy(rssiDbm = -40)), WifiBand.GHZ_2_4, 20, 2_000_000)
        val weak = ChannelAnalyzer.analyze(listOf(ap.copy(rssiDbm = -80)), WifiBand.GHZ_2_4, 20, 2_000_000)
        assertTrue(strong.candidates.first { it.plan.primary == 1 }.load > weak.candidates.first { it.plan.primary == 1 }.load)
        assertTrue(strong.recommendations.first().plan.primary != 1)
        val adjacent = ChannelAnalyzer.analyze(listOf(ap.copy(primaryFrequencyMhz = 2417)), WifiBand.GHZ_2_4, 20, 2_000_000)
        assertTrue(adjacent.candidates.first { it.plan.primary == 1 }.overlappingAps > 0)
    }
    @Test fun staleOrUnknownGeometryDoesNotYieldFalseRecommendations() {
        assertTrue(ChannelAnalyzer.analyze(emptyList(), WifiBand.GHZ_6, 20, 2_000_000).recommendations.isEmpty())
        assertTrue(ChannelAnalyzer.analyze(listOf(ap), WifiBand.GHZ_2_4, 20, 200_000_000).recommendations.isEmpty())
        val wide = ap.copy(bandwidth = ChannelBandwidth.MHZ_80, centerFrequency0Mhz = null)
        assertTrue(ChannelAnalyzer.analyze(listOf(wide), WifiBand.GHZ_2_4, 20, 2_000_000).recommendations.isEmpty())
        assertTrue(ChannelAnalyzer.analyze(listOf(ap.copy(lastSeenElapsedRealtimeMicros = null)), WifiBand.GHZ_2_4, 20, 2_000_000).recommendations.isEmpty())
    }
    @Test fun excludesConnectedBssidsAndDoesNotInventDfsOr320Plans() {
        assertEquals(0, ChannelAnalyzer.analyze(listOf(ap), WifiBand.GHZ_2_4, 20, 2_000_000, setOf(ap.bssid)).samples)
        assertTrue(ChannelAnalyzer.plans(WifiBand.GHZ_5, 80).none { it.dfs })
        assertTrue(ChannelAnalyzer.plans(WifiBand.GHZ_5, 80, true).any { it.dfs })
        val plans = ChannelAnalyzer.plans(WifiBand.GHZ_6, 320)
        assertEquals(6, plans.size)
        assertTrue(plans.all { it.range.lowerMhz >= 5945 && it.range.upperMhz <= 7125 })
        assertTrue(plans.all { WifiFrequencyUtils.is6GhzPsc(WifiFrequencyUtils.channelToFrequencyMhz(it.primary, WifiBand.GHZ_6)!!) })
    }
    @Test fun split80DoesNotPolluteTheGap() {
        val split = ap.copy(primaryFrequencyMhz = 5180, bandwidth = ChannelBandwidth.MHZ_80_PLUS_80,
            centerFrequency0Mhz = 5210, centerFrequency1Mhz = 5530)
        val result = ChannelAnalyzer.analyze(listOf(split), WifiBand.GHZ_5, 20, 2_000_000, includeDfs = true)
        assertEquals(0.0, result.candidates.first { it.plan.primary == 60 }.load, 0.0)
    }
}
