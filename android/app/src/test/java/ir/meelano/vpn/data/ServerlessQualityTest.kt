package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class ServerlessQualityTest {
    @Test fun threeRoundsProduceOnlyMeasuredApplicationMetrics() {
        val tracker = ServerlessQuality()
        tracker.add("a", 1, 1000, true, 100)
        tracker.add("a", 1, 2000, true, 120)
        val samples = tracker.add("a", 1, 3000, true, 140)
        assertEquals(setOf(NetworkCost.Metric.LATENCY, NetworkCost.Metric.JITTER,
            NetworkCost.Metric.RELIABILITY), samples.keys)
        val cost = NetworkCost.evaluate(samples, 3000, 100, ServerlessQuality.WEIGHTS)
        assertNotNull(cost.completeCost)
        assertEquals(.06, samples.getValue(NetworkCost.Metric.LATENCY).cost, 1e-9)
        assertEquals(20.0 / 300, samples.getValue(NetworkCost.Metric.JITTER).cost, 1e-9)
    }
    @Test fun failuresCannotBecomePacketLossOrReviveOldLatency() {
        val tracker = ServerlessQuality()
        repeat(3) { tracker.add("a", 1, it.toLong(), true, 100) }
        val samples = tracker.add("a", 1, 4, false, null)
        assertEquals(setOf(NetworkCost.Metric.RELIABILITY), samples.keys)
    }
    @Test fun missingRoundBreaksVariationPairs() {
        val tracker = ServerlessQuality()
        tracker.add("a", 1, 1, true, 100)
        tracker.add("a", 1, 2, false, null)
        tracker.add("a", 1, 3, true, 200)
        assertFalse(tracker.add("a", 1, 4, true, 300).containsKey(NetworkCost.Metric.JITTER))
    }
    @Test fun networkChangeExpiryAndClockRollbackResetConfidence() {
        for ((generation, at) in listOf(2L to 4L, 1L to 200000L, 1L to 0L)) {
            val tracker = ServerlessQuality()
            repeat(3) { tracker.add("a", 1, it.toLong() + 1, true, 100) }
            val samples = tracker.add("a", generation, at, true, 100)
            assertEquals(setOf(NetworkCost.Metric.LATENCY), samples.keys)
        }
    }
    @Test fun candidatesNeverShareTheirWindows() {
        val tracker = ServerlessQuality()
        repeat(3) { tracker.add("a", 1, it.toLong(), true, 100) }
        assertEquals(setOf(NetworkCost.Metric.LATENCY), tracker.add("b", 1, 4, true, 100).keys)
    }
}
