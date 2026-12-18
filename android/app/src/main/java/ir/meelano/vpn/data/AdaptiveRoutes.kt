package ir.meelano.vpn.data

/** Short-lived, network-scoped evidence; never mutates a node's protocol or credentials. */
object AdaptiveRoutes {
    private data class History(val at: Long, val outcomes: List<Pair<String, Boolean>>)
    private var generation = 0L
    private val histories = LinkedHashMap<String, History>()
    private var dns: Pair<Long, String>? = null
    @Synchronized fun token(): Long = generation
    @Synchronized fun clear() { generation++; histories.clear(); dns = null }
    private fun key(node: FeedNode) = "${node.proto.lowercase(java.util.Locale.ROOT)}|${node.network}|${node.tls}"

    @Synchronized fun record(node: FeedNode, success: Boolean, at: Long, token: Long) {
        if (token != generation) return
        val key = key(node)
        val old = histories.remove(key)?.takeIf { at >= it.at && at - it.at <= 300_000 }
        histories[key] = History(at, (old?.outcomes.orEmpty() + (node.id to success)).takeLast(12))
        while (histories.size > 64) histories.remove(histories.keys.first())
    }

    @Synchronized fun order(nodes: List<FeedNode>, at: Long): List<FeedNode> {
        // Only established, repeatedly failing families are demoted. Unknown families are not
        // labelled good, and a single bad server cannot condemn an entire protocol family.
        fun penalty(node: FeedNode): Int {
            val h = histories[key(node)] ?: return 0
            if (at < h.at || at - h.at > 300_000 || h.outcomes.size < 4) return 0
            return if (h.outcomes.takeLast(4).map { it.first }.distinct().size >= 2 && h.outcomes.takeLast(4).all { !it.second }) 1 else 0
        }
        return nodes.sortedBy(::penalty)
    }

    @Synchronized fun chooseDns(measuredMs: Map<String, Long>, at: Long, token: Long): String? {
        if (token != generation) return null
        val valid = measuredMs.filter { it.key in setOf("google", "cloudflare") && it.value >= 0 }
        val fastest = valid.minByOrNull { it.value }?.key ?: return null
        val previous = dnsProvider("auto", at)
        // Retain a valid incumbent unless the alternative is at least 20% faster.
        val selected = if (previous in valid && fastest != previous &&
            valid.getValue(fastest).toDouble() >= valid.getValue(previous) * .8) previous else fastest
        dns = at to selected
        return selected
    }

    @Synchronized fun recordDns(provider: String, at: Long, token: Long) {
        require(provider == "google" || provider == "cloudflare")
        if (token == generation) dns = at to provider
    }
    @Synchronized fun dnsProvider(requested: String, at: Long): String {
        if (requested != "auto") return requested
        return dns?.takeIf { at >= it.first && at - it.first <= 120_000 }?.second ?: "auto"
    }
}
