package ir.meelano.vpn.data

import java.io.File
import java.util.concurrent.atomic.AtomicLong

/** Only these local history files are removed; feed files and VIP configuration are untouched. */
internal class HealthHistoryFiles(private val directory: File) {
    private val names = listOf(
        "node-health.tsv", "node-health.tsv.tmp",
        "node-health-tunnel-v2.tsv", "node-health-tunnel-v2.tsv.tmp",
        "connection-history-v1.tsv", "connection-history-v1.tsv.tmp",
    )

    fun deleteAll(): Boolean {
        var ok = true
        names.forEach { name ->
            val file = File(directory, name)
            if (file.exists() && (!file.isFile || !file.delete())) ok = false
        }
        return ok
    }
}

/** Old asynchronous writes must not recreate data after the user asks to erase it. */
internal class HealthHistoryEpoch {
    private val value = AtomicLong()
    fun capture(): Long = value.get()
    fun invalidate(): Long = value.incrementAndGet()
    fun isCurrent(token: Long): Boolean = value.get() == token
}
