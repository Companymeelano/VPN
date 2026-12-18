package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class SmartSelectionTest {
    private val a = FeedNode(id = "aaaaaaaaaaaa")
    private val b = FeedNode(id = "bbbbbbbbbbbb")
    private val c = FeedNode(id = "cccccccccccc")
    private fun full(value: Double, time: Long = 1000) = NetworkCost.Metric.values().associateWith {
        NetworkCost.Observation(value, time)
    }

    @Test fun completeMeasurementsActuallyChooseLowerCost() {
        val decision = SmartSelection.rank(listOf(a, b), mapOf(a.id to full(.8), b.id to full(.2)), 1000)
        assertEquals(listOf(b, a), decision.ordered)
        assertEquals(2, decision.completeCandidates)
    }
    @Test fun unknownDoesNotGetFakePerfectScore() {
        val decision = SmartSelection.rank(listOf(a, b), mapOf(b.id to full(.2)), 1000)
        assertEquals(listOf(a, b), decision.ordered)
        assertNull(decision.evaluations.getValue(a.id).completeCost)
    }
    @Test fun partialEvidenceOnlyReordersWhenMathematicallyCertain() {
        val partial = full(1.0).filterKeys { it != NetworkCost.Metric.RELIABILITY }
        val decision = SmartSelection.rank(listOf(a, b), mapOf(a.id to partial, b.id to full(.2)), 1000)
        assertEquals(listOf(b, a), decision.ordered)
    }
    @Test fun staleOrFutureMeasurementsCannotWin() {
        for (time in listOf(1L, 1001L)) {
            val decision = SmartSelection.rank(listOf(a, b), mapOf(b.id to full(0.0, time)), 1000, 100)
            assertEquals(listOf(a, b), decision.ordered)
        }
    }
    @Test fun overlappingIntervalsUseStableTopologicalOrder() {
        val decision = SmartSelection.rank(listOf(a, b, c), mapOf(a.id to full(.8), c.id to full(.2)), 1000)
        // Unknown b overlaps both; c must precede a without invoking an inconsistent comparator.
        assertEquals(listOf(b, c, a), decision.ordered)
    }
    @Test fun tiesDuplicatesAndEmptyInputAreDeterministic() {
        assertEquals(listOf(a, b), SmartSelection.rank(listOf(a, a, b),
            mapOf(a.id to full(.5), b.id to full(.5)), 1000).ordered)
        assertTrue(SmartSelection.rank(emptyList(), emptyMap(), 1000).ordered.isEmpty())
    }
    @Test fun storeMergesMetricsCopiesInputAndClears() {
        SmartMeasurements.clear()
        val input = mutableMapOf(NetworkCost.Metric.LATENCY to NetworkCost.Observation(.2, 1000))
        SmartMeasurements.record(a.id, input)
        input.clear()
        SmartMeasurements.record(a.id, mapOf(NetworkCost.Metric.JITTER to NetworkCost.Observation(.3, 1000)))
        assertEquals(2, SmartMeasurements.snapshot().getValue(a.id).size)
        SmartMeasurements.clear()
        assertTrue(SmartMeasurements.snapshot().isEmpty())
    }
    @Test fun optimizedOrderingMatchesReferenceOnRandomIncompleteData() {
        val random = java.util.Random(42)
        repeat(100) {
            val nodes = (0 until 20).map { FeedNode(id = "%012x".format(it)) }
            val observations = nodes.associate { node -> node.id to full(random.nextDouble())
                .filterKeys { random.nextBoolean() } }
            val costs = nodes.associate { it.id to NetworkCost.evaluate(observations.getValue(it.id), 1000, 100) }
            val pending = nodes.toMutableList()
            val expected = mutableListOf<FeedNode>()
            while (pending.isNotEmpty()) {
                val next = pending.first { candidate -> pending.none { other ->
                    costs.getValue(other.id).maximumCost + 1e-9 < costs.getValue(candidate.id).minimumCost
                } }
                expected += next
                pending.remove(next)
            }
            assertEquals(expected, SmartSelection.rank(nodes, observations, 1000, 100).ordered)
        }
    }

}
