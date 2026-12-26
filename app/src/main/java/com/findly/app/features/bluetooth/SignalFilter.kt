package com.findly.app.features.bluetooth

import com.findly.app.services.RssiSample
import com.findly.app.services.SignalTrend
import kotlin.math.pow

/**
 * Multi-stage RSSI signal filter:
 * 1. Sliding window median filter (rejects multipath spikes)
 * 2. Exponential moving average (smooths jitter)
 * 3. Linear regression slope over recent samples for trend detection
 */
class SignalFilter(
    private val windowSize: Int = 7,
    private val alpha: Float = 0.35f,
    private val maxHistory: Int = 60
) {
    private val rawWindow = ArrayDeque<Int>()
    private val history = ArrayDeque<RssiSample>()
    private var ema: Float? = null

    @Synchronized
    fun addSample(rawDbm: Int, timestampMs: Long = System.currentTimeMillis()): RssiSample {
        if (rawWindow.size >= windowSize) rawWindow.removeFirst()
        rawWindow.addLast(rawDbm)

        val sorted = rawWindow.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2].toFloat()
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2f
        }

        val nextEma = ema?.let { prev -> alpha * median + (1f - alpha) * prev } ?: median
        ema = nextEma

        val sample = RssiSample(timestampMs = timestampMs, rawDbm = rawDbm, filteredDbm = nextEma)
        if (history.size >= maxHistory) history.removeFirst()
        history.addLast(sample)
        return sample
    }

    @Synchronized
    fun getHistory(): List<RssiSample> = history.toList()

    @Synchronized
    fun latestFiltered(): Float? = history.lastOrNull()?.filteredDbm

    @Synchronized
    fun computeTrend(): SignalTrend {
        if (history.size < 5) return SignalTrend.INSUFFICIENT_DATA
        val recent = history.takeLast(10)
        val n = recent.size
        val t0 = recent.first().timestampMs.toFloat()
        var sumX = 0f
        var sumY = 0f
        var sumXY = 0f
        var sumX2 = 0f
        for (s in recent) {
            val x = (s.timestampMs - t0) / 1000f
            val y = s.filteredDbm
            sumX += x
            sumY += y
            sumXY += x * y
            sumX2 += x * x
        }
        val denom = n * sumX2 - sumX * sumX
        if (kotlin.math.abs(denom) < 0.001f) return SignalTrend.STABLE
        val slope = (n * sumXY - sumX * sumY) / denom
        return when {
            slope > 0.45f -> SignalTrend.GETTING_CLOSER
            slope < -0.45f -> SignalTrend.MOVING_FARTHER
            else -> SignalTrend.STABLE
        }
    }

    /**
     * Approximate indoor BLE distance estimate from filtered RSSI.
     * Note: BLE RSSI is affected by walls, hands, and multipath, so this is strictly an estimate.
     */
    fun estimateDistanceMeters(filteredDbm: Float, txPowerAt1m: Float = -59f, pathLossN: Float = 2.4f): Float {
        val ratio = (txPowerAt1m - filteredDbm) / (10f * pathLossN)
        return 10f.pow(ratio).coerceIn(0.2f, 50f)
    }

    @Synchronized
    fun reset() {
        rawWindow.clear()
        history.clear()
        ema = null
    }
}
