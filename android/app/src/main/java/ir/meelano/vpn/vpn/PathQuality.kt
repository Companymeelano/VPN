package ir.meelano.vpn.vpn

import kotlin.math.abs

/** Rolling application-level HTTPS checks, not ICMP/UDP packet loss or throughput. */
data class PathQuality(
    val rounds: Int = 0,
    val failedRounds: Int = 0,
    val latencyMs: Long? = null,
    val variationMs: Long? = null,
) {
    val failurePercent: Int? get() = if (rounds == 0) null else failedRounds * 100 / rounds
}

/** Bounded window; variation compares consecutive successful checks of the same endpoint only. */
class PathQualityTracker(private val maxRounds: Int = 12) {
    private val observations = ArrayDeque<Pair<Boolean, Long?>>()
    @Synchronized fun clear() = observations.clear()
    @Synchronized fun add(result: TunnelProbe.Result): PathQuality {
        val cf = result.checks.firstOrNull { it.id == "cloudflare" && it.status == 204 }
        observations.addLast(result.usable to cf?.latencyMs?.coerceAtLeast(0))
        while (observations.size > maxRounds.coerceAtLeast(2)) observations.removeFirst()
        val times = observations.mapNotNull { it.second }
        val changes = times.zipWithNext { a, b -> abs(a - b) }
        return PathQuality(
            rounds = observations.size,
            failedRounds = observations.count { !it.first },
            // Do not present a previous round's latency as a fresh observation after this
            // endpoint fails, even if another endpoint kept the tunnel usable.
            latencyMs = observations.lastOrNull()?.second,
            variationMs = changes.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size },
        )
    }
}
