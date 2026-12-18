package ir.meelano.vpn.data

import kotlin.math.abs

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
            val times = rounds.mapNotNull { it.latency }.sorted()
            val median = if (times.size % 2 == 0)
                (times[times.size / 2 - 1] + times[times.size / 2]) / 2.0 else times[times.size / 2].toDouble()
            put(NetworkCost.Metric.LATENCY, NetworkCost.latency(median))
            // Adjacent rounds only: failures must not be silently bridged as consecutive samples.
            val differences = rounds.toList().takeLastWhile { it.latency != null }.zipWithNext().mapNotNull { (a, b) ->
                if (a.latency != null && b.latency != null) abs(a.latency - b.latency).toDouble() else null
            }
            if (differences.size >= 2) put(NetworkCost.Metric.JITTER,
                NetworkCost.jitter(differences.average()))
        }
        // Shrink towards neutral. One lucky success is not established reliability.
        if (rounds.size >= 3) {
            val successes = rounds.count { it.usable }
            put(NetworkCost.Metric.RELIABILITY,
                NetworkCost.reliability((successes + 1.0) / (rounds.size + 2.0)))
        }
        return result.toMap()
    }
}
