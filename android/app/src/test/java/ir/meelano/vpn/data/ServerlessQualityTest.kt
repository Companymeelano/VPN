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
        val cost = NetworkCost.evaluate(samples, 3000, 3000, ServerlessQuality.WEIGHTS)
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
    @Test fun failedRoundInvalidatesPreFailureVariationUntilThreeFreshResponses() {
        val tracker = ServerlessQuality()
        repeat(4) { tracker.add("a", 1, it.toLong(), true, 100L + it * 10) }
        tracker.add("a", 1, 4, false, null)
        assertFalse(tracker.add("a", 1, 5, true, 100).containsKey(NetworkCost.Metric.JITTER))
        assertFalse(tracker.add("a", 1, 6, true, 120).containsKey(NetworkCost.Metric.JITTER))
        assertTrue(tracker.add("a", 1, 7, true, 130).containsKey(NetworkCost.Metric.JITTER))
    }
    @Test fun publishingNewRoundDoesNotRenewOldEvidenceAge() {
        val tracker = ServerlessQuality()
        tracker.add("a", 1, 1000, true, 100)
        tracker.add("a", 1, 2000, true, 120)
        val samples = tracker.add("a", 1, 3000, true, 140)
        assertTrue(samples.values.all { it.observedAtMs == 1000L })
        assertNull(NetworkCost.evaluate(samples, 121001, 120000, ServerlessQuality.WEIGHTS).completeCost)
    }
    @Test fun invalidLatenciesAreMissingNotClampedIntoGoodMeasurements() {
        for (latency in listOf(-1L, 120001L, Long.MAX_VALUE)) {
            val samples = ServerlessQuality().add("a", 1, 1, true, latency)
            assertTrue(samples.isEmpty())
        }
    }

    @Test fun failedAttemptDiscardsOnlyThatCandidatesConfidence() {
        val tracker = ServerlessQuality()
        repeat(3) {
            tracker.add("a", 1, it.toLong(), true, 100)
            tracker.add("b", 1, it.toLong(), true, 100)
        }
        tracker.discard("a")
        assertEquals(setOf(NetworkCost.Metric.LATENCY), tracker.add("a", 1, 4, true, 100).keys)
        assertTrue(tracker.add("b", 1, 4, true, 100).containsKey(NetworkCost.Metric.JITTER))
    }

    @Test fun persistentSlowdownOverridesLongFastHistory() {
        val tracker = ServerlessQuality()
        repeat(9) { tracker.add("a", 1, it.toLong(), true, 100) }
        tracker.add("a", 1, 10, true, 1000)
        val slow = tracker.add("a", 1, 11, true, 1000)
        assertEquals(.5, slow.getValue(NetworkCost.Metric.LATENCY).cost, 1e-9)
    }
    @Test fun isolatedSpikeDoesNotOverrideMedianLatency() {
        val tracker = ServerlessQuality()
        repeat(8) { tracker.add("a", 1, it.toLong(), true, 100) }
        val spike = tracker.add("a", 1, 9, true, 10000)
        assertEquals(.05, spike.getValue(NetworkCost.Metric.LATENCY).cost, 1e-9)
        // Spike still contributes to variation: it is not erased from the evidence.
        assertTrue(spike.getValue(NetworkCost.Metric.JITTER).cost > 0)
    }
    @Test fun confidenceRewardsEvidenceNotJustSuccessRatio() {
        val tracker = ServerlessQuality()
        val short = tracker.reliabilityLowerBound(3, 3)
        val established = tracker.reliabilityLowerBound(12, 12)
        assertTrue(established > short)
        assertTrue(established < 1.0)
        assertEquals(.4385, short, .001)
        assertEquals(0.0, tracker.reliabilityLowerBound(0, 12), 1e-9)
        for (n in 1..12) {
            val bounds = (0..n).map { tracker.reliabilityLowerBound(it, n) }
            assertTrue(bounds.all { it.isFinite() && it in 0.0..1.0 })
            assertTrue(bounds.zipWithNext().all { (a, b) -> a <= b })
        }
    }

}
