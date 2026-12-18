package ir.meelano.vpn.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Application-level HTTPS quality, not packet jitter/loss or link capacity. No network I/O. */
class ServerlessQuality {
    private data class Round(val at: Long, val usable: Boolean, val latency: Long?)
    private data class Window(val generation: Long, val rounds: ArrayDeque<Round>)
    private val windows = LinkedHashMap<String, Window>()

    companion object {
        const val MAX_AGE_MS = 120_000L
        // Explicit infrastructure-free profile. The original five-metric defaults stay unchanged.
        val WEIGHTS = NetworkCost.Weights(.50, .30, 0.0, 0.0, .20)
    }

    @Synchronized fun clear() = windows.clear()
    @Synchronized fun discard(nodeId: String) { windows.remove(nodeId) }

    @Synchronized fun add(
        nodeId: String, generation: Long, at: Long, usable: Boolean, endpointLatencyMs: Long?,
    ): Map<NetworkCost.Metric, NetworkCost.Observation> {
        require(at >= 0)
        val previous = windows.remove(nodeId)
        val rounds = if (previous?.generation == generation &&
            previous.rounds.lastOrNull()?.at?.let { at >= it } == true) previous.rounds
            else ArrayDeque()
        while (rounds.firstOrNull()?.let { at - it.at > MAX_AGE_MS } == true) rounds.removeFirst()
        val latency = endpointLatencyMs?.takeIf { usable && it in 0..120_000 }
        rounds.addLast(Round(at, usable, latency))
        while (rounds.size > 12) rounds.removeFirst()
        windows[nodeId] = Window(generation, rounds)
        while (windows.size > 256) windows.remove(windows.keys.first())
        val result = mutableMapOf<NetworkCost.Metric, NetworkCost.Observation>()
        fun put(metric: NetworkCost.Metric, cost: Double?) {
            // Do not refresh the age of old contributing samples merely by publishing a new round.
            if (cost != null) result[metric] = NetworkCost.Observation(cost, rounds.first().at)
        }
        // No stale latency after endpoint failure; require actual current endpoint response.
        if (latency != null) {
            val times = rounds.mapNotNull { it.latency }
            val baseline = median(times)
            // Fast attack / slow recovery: sustained recent slowing must not hide behind a
            // long good history. A single isolated spike cannot dominate a three-sample median.
            val recent = rounds.toList().takeLastWhile { it.latency != null }.takeLast(3).mapNotNull { it.latency }
            val estimate = if (recent.size == 3) max(baseline, median(recent)) else baseline
            put(NetworkCost.Metric.LATENCY, NetworkCost.latency(estimate))
            // Adjacent rounds only: failures must not be silently bridged as consecutive samples.
            val differences = rounds.toList().takeLastWhile { it.latency != null }.zipWithNext().mapNotNull { (a, b) ->
                if (a.latency != null && b.latency != null) abs(a.latency - b.latency).toDouble() else null
            }
            if (differences.size >= 2) put(NetworkCost.Metric.JITTER,
                NetworkCost.jitter(differences.average()))
        }
        // Confidence-aware estimate: do not confuse a lucky short streak with proven reliability.
        // This is a Wilson lower bound for these HTTPS rounds, not packet delivery probability.
        if (rounds.size >= 3) {
            val successes = rounds.count { it.usable }
            put(NetworkCost.Metric.RELIABILITY,
                NetworkCost.reliability(reliabilityLowerBound(successes, rounds.size)))
        }
        return result.toMap()
    }
    private fun median(values: List<Long>): Double {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2.0
            else sorted[middle].toDouble()
    }

    /** Nominal 95% Wilson bound; correlated health rounds are not independent trial guarantees. */
    internal fun reliabilityLowerBound(successes: Int, total: Int): Double {
        require(total > 0 && successes in 0..total)
        val z = 1.959963984540054
        val n = total.toDouble()
        val p = successes / n
        val z2 = z * z
        return ((p + z2 / (2 * n) - z * sqrt(p * (1 - p) / n + z2 / (4 * n * n))) /
            (1 + z2 / n)).coerceIn(0.0, 1.0)
    }

}
