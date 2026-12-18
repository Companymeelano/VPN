package ir.meelano.vpn.data

/** Short-lived, network-scoped evidence; never mutates a node's protocol or credentials. */
object AdaptiveRoutes {
    private data class Outcome(val nodeId: String, val success: Boolean, val at: Long)
    private data class DnsChoice(val at: Long, val provider: String?)
    private var generation = 0L
    private val histories = LinkedHashMap<String, List<Outcome>>()
    private val dns = LinkedHashMap<String, DnsChoice>()
    /** Only verified path outcomes, not permissions, profile parsing or native-core setup errors. */
    fun isProtocolEvidence(success: Boolean, reason: String?): Boolean = success ||
        reason?.substringBefore(':') in setOf("no_internet_through_tunnel", "unexpected_status")

    @Synchronized fun token(): Long = generation
    @Synchronized fun clear() { generation++; histories.clear(); dns.clear() }
    private fun key(node: FeedNode) = listOf(node.proto, node.network.orEmpty(), node.tls.orEmpty())
        .joinToString("|") { it.trim().lowercase(java.util.Locale.ROOT) }

    @Synchronized fun record(node: FeedNode, success: Boolean, at: Long, token: Long) {
        if (token != generation) return
        val key = key(node)
        require(at >= 0)
        val old = histories[key].orEmpty()
        if (old.lastOrNull()?.let { at < it.at } == true) return
        histories.remove(key)
        histories[key] = (old.filter { at >= it.at && at - it.at <= 300_000 } +
            Outcome(node.id, success, at)).takeLast(12)
        while (histories.size > 64) histories.remove(histories.keys.first())
    }

    @Synchronized fun order(nodes: List<FeedNode>, at: Long): List<FeedNode> {
        // Only established, repeatedly failing families are demoted. Unknown families are not
        // labelled good, and a single bad server cannot condemn an entire protocol family.
        fun penalty(node: FeedNode): Int {
            val recent = histories[key(node)].orEmpty().filter { at >= it.at && at - it.at <= 300_000 }.takeLast(4)
            return if (recent.size == 4 && recent.map { it.nodeId }.distinct().size >= 2 &&
                recent.all { !it.success }) 1 else 0
        }
        return nodes.sortedBy(::penalty)
    }

    @Synchronized fun chooseDns(measuredMs: Map<String, Long>, at: Long, token: Long, scope: String = "default"): String? {
        if (token != generation || at < 0) return null
        val existing = dns[scope]
        if (existing != null && at < existing.at) return null
        val valid = measuredMs.filter { it.key in setOf("google", "cloudflare") && it.value >= 0 }
        val fastest = valid.entries.sortedWith(compareBy<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            .firstOrNull()?.key
        if (fastest == null) {
            // Both resolvers failed this fresh window: do not keep recommending an old winner.
            dns.remove(scope)
            dns[scope] = DnsChoice(at, null) // Tombstone rejects older successes arriving late.
            while (dns.size > 64) dns.remove(dns.keys.first())
            return null
        }
        val previous = dnsProvider("auto", at, scope)
        // Retain a valid incumbent unless the alternative is at least 20% faster.
        val selected = if (previous in valid && fastest != previous &&
            valid.getValue(fastest).toDouble() > valid.getValue(previous) * .8) previous else fastest
        dns.remove(scope)
        dns[scope] = DnsChoice(at, selected)
        while (dns.size > 64) dns.remove(dns.keys.first())
        return selected
    }

    @Synchronized fun recordDns(provider: String, at: Long, token: Long, scope: String = "default") {
        require(provider == "google" || provider == "cloudflare")
        if (token == generation && at >= 0 && (dns[scope]?.at ?: -1) <= at) {
            dns.remove(scope)
            dns[scope] = DnsChoice(at, provider)
            while (dns.size > 64) dns.remove(dns.keys.first())
        }
    }
    @Synchronized fun dnsProvider(requested: String, at: Long, scope: String = "default"): String {
        if (requested != "auto") return requested
        return dns[scope]?.takeIf { at >= it.at && at - it.at <= 120_000 }?.provider ?: "auto"
    }
}
