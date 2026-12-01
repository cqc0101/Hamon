package dev.hamon.wifi.data

import dev.hamon.wifi.ui.PreviewFixtures
import org.junit.Assert.*
import org.junit.Test

class RecentWifiObservationsTest {
    private val ap24 = PreviewFixtures.networks[1]
    private val ap5 = PreviewFixtures.networks.first()
    @Test fun partialAndEmptyRoundsKeepTheOtherBandWithoutRefreshingItsTimestamp() {
        val cache = RecentWifiObservations()
        cache.merge(listOf(ap24, ap5), 2_000_000)
        val partial = cache.merge(listOf(ap5), 3_000_000)
        assertEquals(2, partial.networks.size)
        assertEquals(setOf(ap24.bssid.lowercase()), partial.retainedBssids)
        assertEquals(ap24.lastSeenElapsedRealtimeMicros,
            partial.networks.first { it.bssid == ap24.bssid }.lastSeenElapsedRealtimeMicros)
        assertEquals(2, cache.merge(emptyList(), 4_000_000).retainedBssids.size)
    }
    @Test fun expiryAndPermissionClearActuallyRemoveObservations() {
        val cache = RecentWifiObservations()
        cache.merge(listOf(ap24), 2_000_000)
        assertTrue(cache.merge(emptyList(), 182_000_000).networks.isEmpty())
        cache.merge(listOf(ap24), 2_000_000)
        cache.clear()
        assertTrue(cache.merge(emptyList(), 3_000_000).networks.isEmpty())
    }
    @Test fun olderReportsNeverOverwriteNewerSignalMeasurements() {
        val cache = RecentWifiObservations()
        val newer = ap24.copy(rssiDbm = -40, lastSeenElapsedRealtimeMicros = 3_000_000)
        cache.merge(listOf(newer), 4_000_000)
        assertEquals(-40, cache.merge(listOf(ap24), 5_000_000).networks.single().rssiDbm)
    }
}
