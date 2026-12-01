package dev.hamon.wifi.ui

import dev.hamon.wifi.domain.ChannelBandwidth
import org.junit.Assert.*
import org.junit.Test

class SpectrumGeometryTest {
    @Test fun graphUsesWideCentersAndKeeps80Plus80Gap() {
        val network = PreviewFixtures.networks.first().copy(primaryFrequencyMhz = 5180,
            bandwidth = ChannelBandwidth.MHZ_80_PLUS_80, centerFrequency0Mhz = 5210, centerFrequency1Mhz = 5530)
        val envelopes = spectrumEnvelopes(listOf(network), GraphBand.GHZ_5)
        assertEquals(2, envelopes.size)
        assertEquals(5210f, envelopes[0].centerMhz, .01f)
        assertEquals(5530f, envelopes[1].centerMhz, .01f)
        assertTrue(envelopes[0].range.upperMhz < envelopes[1].range.lowerMhz)
        val partial = spectrumEnvelopes(listOf(network.copy(centerFrequency0Mhz = null)), GraphBand.GHZ_5).single()
        assertTrue(partial.primaryOnly)
        assertEquals(5180f, partial.centerMhz, .01f)
    }

    @Test fun missing24GhzWideCenterDoesNotEraseTheAp() {
        val network = PreviewFixtures.networks[2].copy(centerFrequency0Mhz = null)
        assertTrue(network.frequencyRanges.isEmpty())
        val envelope = spectrumEnvelopes(listOf(network), GraphBand.GHZ_2_4).single()
        assertTrue(envelope.primaryOnly)
        assertEquals(2437f, envelope.centerMhz, .01f)
        assertEquals(20.0, envelope.range.upperMhz - envelope.range.lowerMhz, 0.0)
    }

    @Test fun channel14KeepsItsSpecialSpacingAndBandIsolation() {
        val band = GraphBand.GHZ_2_4
        val ordinary = band.frequencyFraction(band.tickFrequency(13).toFloat()) - band.frequencyFraction(band.tickFrequency(12).toFloat())
        val special = band.frequencyFraction(band.tickFrequency(14).toFloat()) - band.frequencyFraction(band.tickFrequency(13).toFloat())
        assertEquals(12f / 5f, special / ordinary, .001f)
        assertEquals(4, spectrumEnvelopes(PreviewFixtures.networks, band).size)
        assertEquals(3, spectrumEnvelopes(PreviewFixtures.networks, GraphBand.GHZ_5).size)
    }

    @Test fun rssiAxisClampsAtBothEnds() {
        assertEquals(0f, rssiFraction(-120), 0f)
        assertEquals(.5f, rssiFraction(-65), 0f)
        assertEquals(1f, rssiFraction(-20), 0f)
    }

    @Test fun crowdedLabelsStayInsidePlotAndDoNotOverlap() {
        val labels = (1..20).map { SpectrumLabel("AP$it", 150f, 100f, 75f, 14f) }
        val plot = LabelBounds(0f, 0f, 320f, 250f)
        val placed = placeSpectrumLabels(labels, plot)
        assertTrue(placed.size > 1)
        placed.forEach { item ->
            assertTrue(item.bounds.left >= plot.left && item.bounds.right <= plot.right)
            assertTrue(item.bounds.top >= plot.top && item.bounds.bottom <= plot.bottom)
            placed.filter { it !== item }.forEach { assertFalse(item.bounds.overlaps(it.bounds)) }
        }
    }
}
