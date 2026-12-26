package ir.meelano.vpn.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Coarse local network-type learning, NOT a unique network fingerprint or ISP diagnosis. */
object NetworkDna {
    enum class Kind { WIFI, MOBILE, ETHERNET }
    enum class Condition { LEARNING, RESPONDING, DEGRADED }
    data class Summary(val rounds: Int, val failures: Int, val medianMs: Long?,
        val condition: Condition, val observedAtMs: Long)
    private data class Round(val at: Long, val usable: Boolean, val latency: Long?)
    private val windows = mutableMapOf<Kind, ArrayDeque<Round>>()
    private val state = MutableStateFlow<Map<Kind, Summary>>(emptyMap())
    val profiles: StateFlow<Map<Kind, Summary>> = state
    const val MAX_AGE_MS = 600_000L
    fun kind(raw: String): Kind? = when (raw) {
        "wifi" -> Kind.WIFI
        "mobile" -> Kind.MOBILE
        "ethernet" -> Kind.ETHERNET
        else -> null
    }

    @Synchronized fun clear() { windows.clear(); state.value = emptyMap() }
    @Synchronized fun record(kind: Kind, now: Long, usable: Boolean, latencyMs: Long?) {
        require(now >= 0)
        val current = windows[kind]
        if (current?.lastOrNull()?.let { now < it.at || now == it.at } == true) return
        // Remove expired profiles across all kinds, not just the currently active one.
        windows.entries.removeAll { (_, rounds) ->
            rounds.lastOrNull()?.let { now >= it.at && now - it.at > MAX_AGE_MS } == true
        }
        val rounds = windows.getOrPut(kind) { ArrayDeque() }
        while (rounds.firstOrNull()?.let { now - it.at > MAX_AGE_MS } == true) rounds.removeFirst()
        rounds.addLast(Round(now, usable, latencyMs?.takeIf { usable && it in 0..120_000 }))
        while (rounds.size > 24) rounds.removeFirst()
        state.value = windows.mapValues { (_, rows) -> summarize(rows.toList()) }
    }

    fun current(kind: Kind?, now: Long): Summary? = state.value[kind]?.takeIf {
        now >= it.observedAtMs && now - it.observedAtMs <= MAX_AGE_MS
    }

    private fun median(values: List<Long>): Long? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }
    private fun summarize(rows: List<Round>): Summary {
        val recent = rows.takeLast(5)
        val tail = rows.takeLast(3)
        val before = rows.dropLast(3)
        val baseline = median(before.mapNotNull { it.latency })
        val latest = median(tail.mapNotNull { it.latency })
        // Require separate baseline and three consecutive valid recent responses.
        val slowed = before.count { it.latency != null } >= 3 && tail.size == 3 &&
            tail.all { it.latency != null } && baseline != null && latest != null &&
            latest > baseline * 1.8 && latest - baseline >= 100
        val condition = when {
            rows.size < 5 -> Condition.LEARNING
            recent.count { !it.usable } >= 2 || slowed -> Condition.DEGRADED
            else -> Condition.RESPONDING
        }
        return Summary(rows.size, recent.count { !it.usable }, median(rows.mapNotNull { it.latency }),
            condition, rows.last().at)
    }
}
