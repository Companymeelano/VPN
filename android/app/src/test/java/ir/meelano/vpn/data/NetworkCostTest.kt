package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class NetworkCostTest {
    private val now = 10000L
    private fun samples(cost: Double) = NetworkCost.Metric.values().associateWith {
        NetworkCost.Observation(cost, now)
    }

    @Test fun defaultsMatchRequestedFormula() {
        val values = listOf(.1, .2, .3, .4, .5)
        val input = NetworkCost.Metric.values().mapIndexed { i, metric ->
            metric to NetworkCost.Observation(values[i], now)
        }.toMap()
        val result = NetworkCost.evaluate(input, now, 100)
        assertEquals(.26, result.completeCost!!, 1e-10)
        assertEquals(1.0, result.measuredWeight, 1e-10)
        assertTrue(result.missing.isEmpty())
    }

    @Test fun absentMetricsDoNotBecomeFakeCompleteScore() {
        val result = NetworkCost.evaluate(mapOf(NetworkCost.Metric.LATENCY to
            NetworkCost.Observation(.5, now)), now, 100)
        assertNull(result.completeCost)
        assertEquals(.15, result.minimumCost, 1e-10)
        assertEquals(.85, result.maximumCost, 1e-10)
        assertEquals(.30, result.measuredWeight, 1e-10)
        assertEquals(4, result.missing.size)
    }

    @Test fun staleFutureAndInvalidMeasurementsAreMissing() {
        for (observation in listOf(NetworkCost.Observation(.2, now - 101),
            NetworkCost.Observation(.2, now + 1), NetworkCost.Observation(Double.NaN, now),
            NetworkCost.Observation(-.1, now), NetworkCost.Observation(1.1, now))) {
            val input = samples(.5) + (NetworkCost.Metric.JITTER to observation)
            assertNull(NetworkCost.evaluate(input, now, 100).completeCost)
        }
    }

    @Test fun customWeightsNormalizeAndDisabledMetricsAreNotRequired() {
        val weights = NetworkCost.Weights(2.0, 0.0, 0.0, 0.0, 0.0)
        val result = NetworkCost.evaluate(mapOf(NetworkCost.Metric.LATENCY to
            NetworkCost.Observation(.25, now)), now, 0, weights)
        assertEquals(.25, result.completeCost!!, 1e-10)
    }

    @Test fun normalizersHaveCorrectDirectionAndRejectInvalidInputs() {
        assertEquals(.5, NetworkCost.latency(1000.0)!!, 0.0)
        assertEquals(.5, NetworkCost.jitter(150.0)!!, 0.0)
        assertEquals(.1, NetworkCost.packetLoss(.1)!!, 0.0)
        assertEquals(.2, NetworkCost.reliability(.8)!!, 1e-10)
        assertEquals(.75, NetworkCost.throughput(25.0, 100.0)!!, 0.0)
        assertNull(NetworkCost.latency(-1.0))
        assertNull(NetworkCost.throughput(1.0, 0.0))
        assertNull(NetworkCost.packetLoss(Double.NaN))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyWeights() { NetworkCost.Weights(0.0, 0.0, 0.0, 0.0, 0.0) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteWeights() { NetworkCost.Weights(latency = Double.NaN) }
}
