package ir.meelano.vpn.net

/** A network change invalidates both cached values and writes from older in-flight lookups. */
internal class NetworkCache<T> {
    private data class Entry<T>(val expiresAt: Long, val value: T)
    private val entries = HashMap<String, Entry<T>>()
    private var generation = 0L

    @Synchronized fun generation(): Long = generation

    @Synchronized fun get(key: String, now: Long): T? {
        val entry = entries[key] ?: return null
        if (now >= entry.expiresAt) {
            entries.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized fun putIfCurrent(key: String, value: T, expiresAt: Long, startedGeneration: Long): Boolean {
        if (startedGeneration != generation) return false
        entries[key] = Entry(expiresAt, value)
        return true
    }

    @Synchronized fun clear() {
        generation++
        entries.clear()
    }
}
