package ir.meelano.vpn.data

/** Lower cost is better. Inputs are normalized measured costs, never protocol/country guesses. */
object NetworkCost {
    enum class Metric { LATENCY, JITTER, PACKET_LOSS, THROUGHPUT, RELIABILITY }

    data class Weights(
        val latency: Double = .30,
        val jitter: Double = .20,
        val packetLoss: Double = .20,
        val throughput: Double = .20,
        val reliability: Double = .10,
    ) {
        internal fun values() = listOf(latency, jitter, packetLoss, throughput, reliability)
        init {
            require(values().all { it.isFinite() && it >= 0 }) { "Invalid network weights" }
            require(values().sum().let { it.isFinite() && it > 0 }) { "Empty network weights" }
        }
    }

    data class Observation(val cost: Double, val observedAtMs: Long)
    data class Result(
        /** Null until every enabled metric is measured and fresh. */
        val completeCost: Double?,
        /** Diagnostic only: bounds, not an invented estimate for missing measurements. */
        val minimumCost: Double,
        val maximumCost: Double,
        val measuredWeight: Double,
        val missing: Set<Metric>,
    )

    fun evaluate(
        observations: Map<Metric, Observation>,
        nowMs: Long,
        maxAgeMs: Long,
        weights: Weights = Weights(),
    ): Result {
        require(maxAgeMs >= 0 && nowMs >= 0)
        val raw = weights.values()
        val total = raw.sum()
        var known = 0.0
        var coverage = 0.0
        val missing = mutableSetOf<Metric>()
        Metric.values().forEachIndexed { index, metric ->
            val weight = raw[index] / total
            if (weight == 0.0) return@forEachIndexed
            val sample = observations[metric]
            if (sample == null || !sample.cost.isFinite() || sample.cost !in 0.0..1.0 ||
                sample.observedAtMs < 0 || sample.observedAtMs > nowMs ||
                nowMs - sample.observedAtMs > maxAgeMs) {
                missing += metric
            } else {
                known += weight * sample.cost
                coverage += weight
            }
        }
        val lower = known.coerceIn(0.0, 1.0)
        val measured = coverage.coerceIn(0.0, 1.0)
        return Result(if (missing.isEmpty()) lower else null, lower,
            (lower + 1.0 - measured).coerceIn(lower, 1.0), measured, missing.toSet())
    }

    /** Linear bounded costs. Throughput and success ratio invert because more is better. */
    fun latency(ms: Double, ceilingMs: Double = 2000.0): Double? = bounded(ms, ceilingMs)
    fun jitter(ms: Double, ceilingMs: Double = 300.0): Double? = bounded(ms, ceilingMs)
    fun packetLoss(fraction: Double): Double? = fraction.takeIf { it.isFinite() && it in 0.0..1.0 }
    fun reliability(successFraction: Double): Double? = packetLoss(successFraction)?.let { 1.0 - it }
    fun throughput(bitsPerSecond: Double, targetBitsPerSecond: Double): Double? =
        bounded(bitsPerSecond, targetBitsPerSecond)?.let { 1.0 - it }

    private fun bounded(value: Double, ceiling: Double): Double? =
        if (!value.isFinite() || value < 0 || !ceiling.isFinite() || ceiling <= 0) null
        else (value / ceiling).coerceIn(0.0, 1.0)
}
