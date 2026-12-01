package dev.hamon.wifi.domain

import org.junit.Assert.*
import org.junit.Test

class WifiFrequencyUtilsTest {
    @Test fun specialChannelsAndInvalidFrequencies() {
        assertEquals(14, WifiFrequencyUtils.frequencyToChannel(2484))
        assertEquals(2, WifiFrequencyUtils.frequencyToChannel(5935))
        assertEquals(5935, WifiFrequencyUtils.channelToFrequencyMhz(2, WifiBand.GHZ_6))
        assertEquals(36, WifiFrequencyUtils.frequencyToChannel(5180))
        assertEquals(182, WifiFrequencyUtils.frequencyToChannel(4910))
        assertEquals(233, WifiFrequencyUtils.frequencyToChannel(7115))
        listOf(0, 2407, 2413, 2482, 5900, 5950, 5960, 7120).forEach {
            assertNull("$it must be rejected", WifiFrequencyUtils.frequencyToChannel(it))
        }
        assertNull(WifiFrequencyUtils.channelToFrequencyMhz(0, WifiBand.GHZ_2_4))
        assertNull(WifiFrequencyUtils.channelToFrequencyMhz(234, WifiBand.GHZ_6))
    }

    @Test fun allSupportedChannelIndicesRoundTrip() {
        val channels = mapOf(
            WifiBand.GHZ_2_4 to (1..14).toList(),
            WifiBand.GHZ_5 to ((1..179).toList() + (182..196).toList()),
            WifiBand.GHZ_6 to (1..233).toList()
        )
        channels.forEach { (band, indices) -> indices.forEach { channel ->
            val frequency = requireNotNull(WifiFrequencyUtils.channelToFrequencyMhz(channel, band))
            assertEquals(channel, WifiFrequencyUtils.frequencyToChannel(frequency))
            assertEquals(band, WifiFrequencyUtils.bandOf(frequency))
        } }
    }

    @Test fun pscAndPrimary20AreDifferentFromGridIndices() {
        val psc = WifiFrequencyUtils.pscFrequenciesMhz()
        assertEquals(15, psc.size)
        assertEquals(5975, psc.first())
        assertEquals(7095, psc.last())
        psc.forEach {
            assertTrue(WifiFrequencyUtils.is6GhzPsc(it))
            assertTrue(WifiFrequencyUtils.is6GhzPrimary20Mhz(it))
        }
        assertFalse(WifiFrequencyUtils.is6GhzPsc(5935))
        assertFalse(WifiFrequencyUtils.is6GhzPsc(5955))
        assertTrue(WifiFrequencyUtils.is6GhzPrimary20Mhz(5935))
        assertFalse(WifiFrequencyUtils.is6GhzPrimary20Mhz(5980))
        assertFalse(WifiFrequencyUtils.is6GhzPsc(5180))
    }

    @Test fun wideChannelUsesSegmentCenterAndDoesNotGuess() {
        assertEquals(listOf(FrequencyRange(5170.0, 5250.0)),
            WifiFrequencyUtils.channelRanges(5180, ChannelBandwidth.MHZ_80, 5210, null))
        assertEquals(listOf(FrequencyRange(5945.0, 6265.0)),
            WifiFrequencyUtils.channelRanges(5955, ChannelBandwidth.MHZ_320, 6105, null))
        assertTrue(WifiFrequencyUtils.channelRanges(5180, ChannelBandwidth.MHZ_80, null, null).isEmpty())
        assertEquals(listOf(FrequencyRange(2402.0, 2422.0)),
            WifiFrequencyUtils.channelRanges(2412, ChannelBandwidth.MHZ_20, null, null))
    }

    @Test fun split80Plus80HasTwoRangesAndNoGapCoverage() {
        val ranges = WifiFrequencyUtils.channelRanges(5180, ChannelBandwidth.MHZ_80_PLUS_80, 5210, 5530)
        assertEquals(listOf(FrequencyRange(5170.0, 5250.0), FrequencyRange(5490.0, 5570.0)), ranges)
        assertFalse(ranges.any { it.overlaps(FrequencyRange(5300.0, 5320.0)) })
        assertTrue(WifiFrequencyUtils.channelRanges(5180, ChannelBandwidth.MHZ_80_PLUS_80, 5210, null).isEmpty())
    }
}
