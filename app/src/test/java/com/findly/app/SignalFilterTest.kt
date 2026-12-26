package com.findly.app

import com.findly.app.features.bluetooth.SignalFilter
import com.findly.app.services.SignalTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalFilterTest {

    @Test
    fun medianAndEmaRejectSingleSpike() {
        val filter = SignalFilter(windowSize = 5, alpha = 0.4f)
        filter.addSample(-70, 1000L)
        filter.addSample(-69, 2000L)
        filter.addSample(-30, 3000L) // multipath spike
        filter.addSample(-70, 4000L)
        val res = filter.addSample(-68, 5000L)
        assertTrue("Filtered RSSI should reject the -30 dBm spike", res.filteredDbm < -60f)
    }

    @Test
    fun trendDetectsGettingCloser() {
        val filter = SignalFilter()
        val base = 10_000L
        val samples = listOf(-85, -82, -79, -75, -71, -67, -63, -60)
        samples.forEachIndexed { idx, dbm ->
            filter.addSample(dbm, base + idx * 1000L)
        }
        assertEquals(SignalTrend.GETTING_CLOSER, filter.computeTrend())
    }

    @Test
    fun trendDetectsMovingFarther() {
        val filter = SignalFilter()
        val base = 10_000L
        val samples = listOf(-58, -62, -66, -70, -75, -79, -83, -88)
        samples.forEachIndexed { idx, dbm ->
            filter.addSample(dbm, base + idx * 1000L)
        }
        assertEquals(SignalTrend.MOVING_FARTHER, filter.computeTrend())
    }
}
