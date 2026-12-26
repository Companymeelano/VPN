package ir.meelano.vpn.data

/** Conservative ordering based only on available observations; this is not measured packet loss. */
object ConnectionQuality {
    /** Feed reliability and TCP pre-probe counts are not local tunnel outcomes. */
    fun scoreFor(node: FeedNode, nowMs: Long = System.currentTimeMillis()): Double {
        val fresh = NodeHealthLedger.isFresh(node.tunnelObservedAtMs, nowMs)
        return score(if (fresh) node.tunnelReliability ?: 0.5f else 0.5f,
            if (fresh) node.tunnelSamples else 0,
            node.latencyMs ?: if (fresh) node.tunnelLatencyMs else null)
    }

    fun score(reliability: Float, samples: Int, latencyMs: Long?): Double {
        val count = samples.coerceIn(0, 100)
        val r = if (reliability.isFinite()) reliability.coerceIn(0f, 1f).toDouble() else 0.5
        // Shrink sparse histories towards neutral: one lucky sample must not dominate.
        val confidence = count.toDouble() / (count + 5.0)
        val observed = 0.5 + (r - 0.5) * confidence
        val latency = latencyMs?.takeIf { it >= 0 }?.coerceAtMost(2_000)?.toDouble()
        val latencyScore = latency?.let { 1.0 - it / 2_000.0 } ?: 0.35
        return observed * 0.8 + latencyScore * 0.2
    }
}
