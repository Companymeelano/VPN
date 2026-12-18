package ir.meelano.vpn.data

import java.util.Locale

/** Bounded local event timeline. It deliberately stores no host, network identity, or free-form error. */
internal class ConnectionHistory(
    private val maxEvents: Int = 100,
    private val maxAgeMs: Long = 7L * 24 * 60 * 60 * 1000,
) {
    data class Event(val nodeId: String, val success: Boolean, val latencyMs: Long?, val atMs: Long)
    private val events = mutableListOf<Event>()

    @Synchronized fun add(nodeId: String, success: Boolean, latencyMs: Long?, atMs: Long): Boolean {
        if (!validId(nodeId) || atMs <= 0) return false
        val key = nodeId.lowercase(Locale.ROOT)
        // Wall-clock rollback makes ordering ambiguous; fail closed rather than resurfacing future rows.
        if (events.lastOrNull()?.let { atMs < it.atMs } == true) events.clear()
        // Prevent a duplicate callback from manufacturing another result for the same node/time.
        if (events.lastOrNull { it.nodeId == key }?.let { atMs <= it.atMs } == true) return false
        val safeLatency = latencyMs?.takeIf { success && it in 0..120_000 }
        events.removeAll { atMs >= it.atMs && atMs - it.atMs > maxAgeMs }
        events += Event(key, success, safeLatency, atMs)
        events.sortBy { it.atMs }
        while (events.size > maxEvents.coerceAtLeast(1)) events.removeAt(0)
        return true
    }

    @Synchronized fun snapshot(nowMs: Long): List<Event> = events.filter {
        nowMs >= it.atMs && nowMs - it.atMs <= maxAgeMs
    }.toList()

    /** Four-field TSV schema; no raw error, node label, host, or credentials ever enter this file. */
    @Synchronized fun encode(): String = events.takeLast(maxEvents.coerceAtLeast(1)).joinToString("\n") {
        "${it.nodeId}\t${if (it.success) 1 else 0}\t${it.latencyMs ?: -1}\t${it.atMs}"
    }

    @Synchronized fun restore(text: String, nowMs: Long) {
        events.clear()
        text.lineSequence().take(maxEvents.coerceAtLeast(1) * 2).forEach { line ->
            val fields = line.trim().split('\t')
            if (fields.size != 4 || !validId(fields[0])) return@forEach
            val success = when (fields[1]) { "1" -> true; "0" -> false; else -> return@forEach }
            val rawLatency = fields[2].toLongOrNull() ?: return@forEach
            val at = fields[3].toLongOrNull()?.takeIf { it > 0 } ?: return@forEach
            if (nowMs < at || nowMs - at > maxAgeMs) return@forEach
            add(fields[0], success, rawLatency.takeIf { it >= 0 }, at)
        }
        while (events.size > maxEvents.coerceAtLeast(1)) events.removeAt(0)
    }

    @Synchronized fun clear() = events.clear()
    @Synchronized fun size() = events.size

    private fun validId(id: String): Boolean = id.length in 8..64 &&
        id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
}
