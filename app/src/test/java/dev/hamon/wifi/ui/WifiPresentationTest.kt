package dev.hamon.wifi.ui

import dev.hamon.wifi.domain.WifiBand
import org.junit.Assert.*
import org.junit.Test

class WifiPresentationTest {
    @Test fun filtersAndSearchUseSsidOrBssid() {
        val all = PreviewFixtures.networks
        assertEquals(4, presentNetworks(all, BandFilter.GHZ_2_4, "", NetworkSort.RSSI).size)
        assertTrue(presentNetworks(all, BandFilter.GHZ_5, "", NetworkSort.RSSI).all { it.band == WifiBand.GHZ_5 })
        assertEquals(1, presentNetworks(all, BandFilter.ALL, "  lab  ", NetworkSort.RSSI).size)
        assertEquals(1, presentNetworks(all, BandFilter.ALL, "a2:10:20:30:40:06", NetworkSort.RSSI).size)
        assertEquals(1, presentNetworks(all, BandFilter.GHZ_2_4, "隐藏", NetworkSort.RSSI).size)
        assertTrue(presentNetworks(all, BandFilter.GHZ_6, "Lab", NetworkSort.RSSI).isEmpty())
    }

    @Test fun bothSortModesAreNumericAndDeterministic() {
        val all = PreviewFixtures.networks
        val rssi = presentNetworks(all, BandFilter.ALL, "", NetworkSort.RSSI)
        assertEquals(rssi.map { it.rssiDbm }.sortedDescending(), rssi.map { it.rssiDbm })
        val channels = presentNetworks(all, BandFilter.ALL, "", NetworkSort.CHANNEL)
        assertEquals(channels.map { it.channel }.sortedBy { it }, channels.map { it.channel })
        assertEquals(channels, presentNetworks(all.reversed(), BandFilter.ALL, "", NetworkSort.CHANNEL))
    }

    @Test fun signalThresholdBoundariesAreExplicit() {
        assertEquals(SignalTier.STRONG, signalTier(-55))
        assertEquals(SignalTier.GOOD, signalTier(-56))
        assertEquals(SignalTier.GOOD, signalTier(-67))
        assertEquals(SignalTier.FAIR, signalTier(-68))
        assertEquals(SignalTier.FAIR, signalTier(-80))
        assertEquals(SignalTier.WEAK, signalTier(-81))
    }
}
