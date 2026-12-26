package ir.meelano.vpn.data

/** Conservative five-metric selector. Missing measurements remain intervals, never zero costs. */
object SmartSelection {
    data class Decision(
        val ordered: List<FeedNode>,
        val evaluations: Map<String, NetworkCost.Result>,
        val completeCandidates: Int,
    )

    /**
     * A outranks B only when A's worst possible cost is strictly below B's best possible cost.
     * Overlapping intervals keep the existing fallback order. Topological ordering is essential:
     * a pairwise comparator mixing dominance and fallback can violate comparator transitivity.
     */
    fun rank(
        fallback: List<FeedNode>,
        measurements: Map<String, Map<NetworkCost.Metric, NetworkCost.Observation>>,
        nowMs: Long,
        maxAgeMs: Long = 120_000,
        weights: NetworkCost.Weights = NetworkCost.Weights(),
    ): Decision {
        val nodes = fallback.distinctBy { it.id }
        val costs = nodes.associate { node -> node.id to NetworkCost.evaluate(
            measurements[node.id].orEmpty(), nowMs, maxAgeMs, weights) }
        // The minimum upper bound is monotone as nodes leave the pool. Release eligible
        // intervals in lower-bound order, then choose their earliest fallback position.
        // This is O(n log n), not a quadratic/cubic scan over a large public feed.
        val byLower = nodes.indices.sortedBy { costs.getValue(nodes[it].id).minimumCost }
        val uppers = java.util.TreeMap<Double, Int>()
        nodes.forEach { node ->
            val upper = costs.getValue(node.id).maximumCost
            uppers[upper] = (uppers[upper] ?: 0) + 1
        }
        val ready = java.util.PriorityQueue<Int>()
        val result = ArrayList<FeedNode>(nodes.size)
        var cursor = 0
        while (result.size < nodes.size) {
            val threshold = uppers.firstKey() + 1e-9
            while (cursor < byLower.size &&
                costs.getValue(nodes[byLower[cursor]].id).minimumCost <= threshold) {
                ready.add(byLower[cursor++])
            }
            val next = nodes[ready.remove()]
            result += next
            val upper = costs.getValue(next.id).maximumCost
            val count = uppers.getValue(upper)
            if (count == 1) uppers.remove(upper) else uppers[upper] = count - 1
        }
        return Decision(result, costs, costs.values.count { it.completeCost != null })
    }
}

/** Ephemeral observations only: never imported from a public feed or serialized with credentials. */
object SmartMeasurements {
    private val measurements = LinkedHashMap<String, Map<NetworkCost.Metric, NetworkCost.Observation>>()

    private var generation = 0L
    @Synchronized fun token(): Long = generation

    /** Replace one measurement window atomically; never combine unrelated partial windows. */
    @Synchronized fun record(
        nodeId: String,
        samples: Map<NetworkCost.Metric, NetworkCost.Observation>,
        expectedGeneration: Long,
    ): Boolean {
        if (expectedGeneration != generation) return false
        require(nodeId.matches(Regex("[a-zA-Z0-9_-]{8,64}")))
        require(samples.isNotEmpty())
        require(samples.values.all { it.cost.isFinite() && it.cost in 0.0..1.0 && it.observedAtMs >= 0 })
        require(samples.values.map { it.observedAtMs }.distinct().size == 1) {
            "Measurements must share one completed measurement window"
        }
        val previousTime = measurements[nodeId]?.values?.firstOrNull()?.observedAtMs
        if (previousTime != null && samples.values.first().observedAtMs < previousTime) return false
        measurements.remove(nodeId)
        measurements[nodeId] = samples.toMap()
        while (measurements.size > 256) measurements.remove(measurements.keys.first())
        return true
    }

    @Synchronized fun discard(nodeId: String, expectedGeneration: Long) {
        if (expectedGeneration == generation) measurements.remove(nodeId)
    }

    @Synchronized fun clear() { generation++; measurements.clear() }
    @Synchronized fun snapshot(): Map<String, Map<NetworkCost.Metric, NetworkCost.Observation>> =
        measurements.mapValues { it.value.toMap() }

    fun rank(fallback: List<FeedNode>, nowMs: Long = android.os.SystemClock.elapsedRealtime()): SmartSelection.Decision =
        SmartSelection.rank(fallback, snapshot(), nowMs, weights = ServerlessQuality.WEIGHTS)
}
