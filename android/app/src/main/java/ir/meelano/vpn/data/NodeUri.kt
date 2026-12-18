package ir.meelano.vpn.data

import ir.meelano.vpn.net.IpFamily
import java.net.URLDecoder
import java.util.Locale

/**
 * In-app ingestion of raw proxy configs, so the app can build its own lists without the /v/ host.
 *
 * This is deliberately a *subset* of `backend/v/lib/Parser.php`, and the difference is on purpose: the
 * server also probes 900 candidates, gates them through CONNECT to Google/Cloudflare, keeps a ban ledger
 * and ranks by reliability over days. A phone must not do that - it would burn battery and the mobile
 * quota, and much of it would fail anyway, because the outbound path from a phone inside Iran is exactly
 * what the host was built to work around. What a phone *can* do cheaply:
 *
 *   - decode whatever the user pastes (their own configs: a VIP list needs no server at all);
 *   - read public lists and keep the lines that parse cleanly;
 *   - TCP-probe the head of the result (parallel, a few hundred ms - see DirectFeed);
 *   - mask the vendor's remark with the server's own rule: the app shows its brand + a country, never
 *     the upstream service's name.
 *
 * Pure JVM on purpose (no `android.*`, no org.json): that is what makes it unit-testable in CI, where
 * every Android and org.json call is a stub returning zero.
 */
object NodeUri {

    /** Ciphers a dialer can actually use. Kept in sync with `Parser::$ssMethods` on the server. */
    private val SS_METHODS = setOf(
        "aes-128-gcm", "aes-192-gcm", "aes-256-gcm",
        "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr",
        "chacha20-ietf", "chacha20-ietf-poly1305", "chacha20-poly1305", "xchacha20-ietf-poly1305",
        "sodium:chacha20-ietf-poly1305", "sodium:aes-256-gcm",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305",
        "rc4-md5", "bf-cfb", "cast5-cfb", "idea-cfb", "rc2-cfb", "seed-cfb",
    )

    /**
     * Protocols this app can hand to a core. Anything else is refused, not half-built.
     * `hysteria2` is the long spelling AndroidManifest declares in its intent filter, so the share
     * sheet can hand us one; it normalises to `hy2`, which is what `CoreApi` and `Ladder` speak.
     */
    private val TUNNEL_SCHEMES = setOf("vless", "vmess", "trojan", "ss", "http", "https", "socks5", "socks5h", "socks")

    private val URI_RE = Regex("""(?i)\b(vless|vmess|trojan|ss|https?|socks5h?|socks)://[^\s"'<>\\]+""")
    private val PROXY_LINE = Regex(
        """(?i)^(?:(socks5h|socks5|socks|https|http)://)?(?:([^\s:@/]+)(?::([^\s:@/]*))?@)?""" +
            """((?:\d{1,3}\.){3}\d{1,3}|[a-z0-9._-]+):(\d{2,5})(.*)$"""
    )
    private const val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=\n\r"

    /**
     * A blob of anything: pasted configs, a subscription link's body, an HTML page, a Telegram export,
     * or a JSON list. `tier` decides the label (and what the connect path is allowed to do with it).
     */
    fun parseBlob(
        blob: String,
        tier: String,
        brand: String,
        proxyHint: String? = null,
        maxNodes: Int = 240,
    ): List<FeedNode> {
        val text = blob.trim()
        if (text.isEmpty() || maxNodes <= 0) return emptyList()
        val out = LinkedHashMap<String, FeedNode>()

        // 1) every scheme:// token, wherever it hides (works on HTML and exports, not just clean lists).
        // Stop lazily: some public wiki files are tens of megabytes and parsing all rows only to keep
        // the first few hundred caused long first-launch stalls and avoidable allocation spikes.
        for (m in URI_RE.findAll(text)) {
            parseUri(m.value.trim().trimEnd(',', ';', '"', '\'', ')', ']'))?.let { out.getOrPut(it.id) { it } }
            if (out.size >= maxNodes) break
        }

        // 2) one base64 line with no visible scheme: a subscription string. Unwrap it and try again.
        if (out.isEmpty() && !text.contains("://") && text.none { it == '\n' } && text.length in 24..400_000) {
            decodeBase64(text)?.let { inner ->
                for (m in URI_RE.findAll(inner)) {
                    parseUri(m.value.trim().trimEnd(',', ';', '"', '\'', ')', ']'))
                        ?.let { out.getOrPut(it.id) { it } }
                    if (out.size >= maxNodes) break
                }
            }
        }

        // 3) bare proxy lines: ip:port, user:pass@ip:port, ip:port:user:pass
        if (out.size < maxNodes) {
            for (rawLine in text.lineSequence()) {
                val line = rawLine.trim().trim(',', ';', '"', '\'', '<', '>', '(', ')')
                if (line.isEmpty() || line.startsWith("#") || line.contains("://")) continue
                parseProxyLine(line, proxyHint)?.let { out.getOrPut(it.id) { it } }
                if (out.size >= maxNodes) break
            }
        }

        // 4) a JSON list of {ip,port,proto,…} objects (monosans/jetkai shape - already geolocated upstream)
        if (out.size < maxNodes && (text[0] == '[' || text[0] == '{')) {
            jsonNodes(text, maxNodes - out.size)?.let { list -> list.forEach { out.getOrPut(it.id) { it } } }
        }

        return out.values.map { mask(it.copy(tier = tier), brand) }
    }

    /** One `scheme://…` line. Null when the line cannot possibly connect. */
    fun parseUri(token: String): FeedNode? {
        val schemeEnd = token.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = when (val raw = token.substring(0, schemeEnd).lowercase(Locale.ROOT)) {
            "socks", "socks5h" -> "socks5"
            else -> raw
        }
        if (scheme !in TUNNEL_SCHEMES) return null
        if (scheme in setOf("http", "https", "socks5")) return parseProxyLine(token)
        var rest = token.substring(schemeEnd + 3)
        val remark = unescape(rest.substringAfter('#', ""))
        rest = rest.substringBefore('#')
        val q = parseQuery(rest.substringAfter('?', ""))
        // Do not silently accept an explicit request to bypass certificate verification, including SS links.
        if (listOf("allowinsecure", "insecure").any { isTrueFlag(q[it]) }) return null
        val authority = rest.substringBefore('?')
        val cred = authority.substringBefore('@', "")
        val hostPort = authority.substringAfterLast('@')
        // Bracketed IPv6 literals ([2001:db8::1]:443) used to be mangled by the naive
        // first-colon split below (host became "", the node was dropped). Panels on v6-only
        // hosts exist, and a share link the user pastes must not silently lose its server.
        val host: String
        val port: Int?
        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            host = if (close > 1) hostPort.substring(1, close) else ""
            port = if (close >= 0) {
                hostPort.substring(close + 1).removePrefix(":").takeWhile { it.isDigit() }.toIntOrNull()
            } else null
        } else {
            host = hostPort.substringBefore(':').trim()
            port = hostPort.substringAfter(':', "").takeWhile { it.isDigit() }.toIntOrNull()
        }

        // vmess carries its whole body base64'd in the userinfo: host, port and everything else is inside
        if (scheme == "vmess") {
            val j = decodeBase64(cred.ifBlank { authority }) ?: return null
            val o = MiniJson.parse(j) as? Map<*, *> ?: return null
            if (o.entries.any { (key, value) ->
                    key is String && key.lowercase(Locale.ROOT) in setOf("allowinsecure", "insecure") && isTrueFlag(value)
                }) return null
            // the classic vmess bug: dialing `host` (a CDN front, meant for the Host header) instead of
            // `add`. It connects to something and blames nothing, so every node in existence looks alive.
            val h = (o["add"] ?: o["address"])?.toString()?.ifBlank { null } ?: return null
            val p = o["port"].toString().trim('"').toIntOrNull() ?: return null
            if (!isPublicAddress(h) || p !in 1..65535) return null
            val uid = o["id"]?.toString()?.ifBlank { null } ?: return null
            return FeedNode(
                id = id(scheme, h, p, uid, null), slot = 0, name = "", subtitle = "", cc = ccFrom(o["ps"]?.toString() ?: remark),
                tier = "vip", proto = scheme, host = h, port = p,
                userId = uid,
                alterId = o["aid"]?.toString()?.trim('"')?.toIntOrNull() ?: 0,
                cipher = (o["scy"]?.toString()?.ifBlank { null } ?: "auto"),
                network = o["net"]?.toString()?.ifBlank { null },
                hostHeader = o["host"]?.toString()?.ifBlank { null },
                path = o["path"]?.toString()?.ifBlank { null }?.let { unescape(it) },
                tls = o["tls"]?.toString()?.ifBlank { null },
                raw = token,
            )
        }

        if (port == null || port !in 1..65535 || !isPublicAddress(host)) return null
        val base = FeedNode(
            id = "", slot = 0, name = "", subtitle = "", cc = ccFrom(remark),
            tier = "vip", proto = scheme, host = host, port = port, raw = token,
        )
        return when (scheme) {
            "ss" -> {
                val cred2 = ssCredentials(cred) ?: return null
                base.copy(
                    password = cred2.second, method = cred2.first,
                    id = id(scheme, host, port, cred2.second, cred2.first),
                    // mirrors Parser.php::finalize(): SIP002 carries the transport in ?type=... and the
                    // plugin hints in the same query; dropping them dialed every ss over bare tcp even
                    // when the share link said type=ws&host=..., which never connects.
                    network = q["type"]?.takeIf { it.isNotBlank() && it != "tcp" } ?: "tcp",
                    tls = q["security"]?.takeIf { it.isNotBlank() && it != "none" }
                        ?: q["type"]?.takeIf { it == "tls" },
                    sni = q["sni"],
                    path = q["path"]?.ifBlank { null }?.let { unescape(it) },
                    hostHeader = q["host"]?.ifBlank { null },
                )
            }

            else -> {
                val secret = cred.ifBlank { null }
                // None of these dial without their secret - trojan/hy2 need the password, vless the uuid.
                // A half-built row is worse than no row: the user taps it, it fails, and the app is to blame.
                if (secret == null) return null
                base.copy(
                    id = id(scheme, host, port, secret ?: q["pbk"], q["sid"]),
                    userId = if (scheme == "vless") secret else null,
                    password = if (scheme == "vless") null else secret,
                    tls = when {
                        q["security"] == "reality" -> "reality"
                        q["security"]?.isNotBlank() == true -> q["security"]
                        q["allowinsecure"] != null || q["insecure"] != null -> "tls"
                        else -> null
                    },
                    network = q["type"]?.ifBlank { null },
                    sni = q["sni"] ?: q["peer"],
                    path = q["path"]?.ifBlank { null }?.let { unescape(it) },
                    hostHeader = q["host"]?.ifBlank { null },
                    serviceName = q["servicename"]?.ifBlank { null } ?: q["service_name"]?.ifBlank { null },
                    alpn = q["alpn"]?.ifBlank { null },
                    flow = q["flow"]?.ifBlank { null },
                    pbk = q["pbk"]?.ifBlank { null },
                    sid = q["sid"]?.ifBlank { null },
                    // v2rayN writes `fingerprint=`, sing-box-style links write `fp=`, a few panels `sfp=`.
                    // All three mean the same thing, and Reality without it is just a plain TLS dial.
                    fingerprint = q["fp"]?.ifBlank { null } ?: q["fingerprint"]?.ifBlank { null }
                        ?: q["sfp"]?.ifBlank { null },
                    insecure = q["allowinsecure"] == "1" || q["insecure"] == "1",
                )
            }
        }
    }

    private fun isTrueFlag(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is Number -> value.toDouble() == 1.0
        is String -> value.trim().equals("true", ignoreCase = true) || value.trim() == "1"
        else -> false
    }

    /** `ip:port`, `user:pass@ip:port`, `ip:port:user:pass`, and the `socks5://…` spelling. */
    fun parseProxyLine(line: String, protocolHint: String? = null): FeedNode? {
        val m = PROXY_LINE.matchEntire(line) ?: return null
        val (scheme, user, pass, hostRaw, portRaw, tail) = m.destructured
        val host = hostRaw.trim('[', ']')
        val port = portRaw.toIntOrNull() ?: return null
        if (port !in 1..65535 || !isPublicAddress(host)) return null

        // `ip:port:user:pass` - the format half the free lists still ship
        var u = user.ifBlank { null }
        var p = pass?.ifBlank { null }
        if (u == null && tail.isNotBlank()) {
            val extra = tail.trimStart(':', '/').split(':', limit = 2)
            if (extra.size == 2) {
                u = extra[0].ifBlank { null }
                p = extra[1].ifBlank { null }
            }
        }
        val explicit = scheme.lowercase(Locale.ROOT)
        val hinted = protocolHint?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val proto0 = explicit.ifBlank { hinted.ifBlank { if (port in setOf(1080, 10808, 4145)) "socks5" else "http" } }
        val proto = when (proto0) {
            "socks", "socks5h" -> "socks5"
            else -> proto0
        }
        if (proto !in setOf("http", "https", "socks5")) return null
        return FeedNode(
            id = id(proto, host, port, u, p), slot = 0, name = "", subtitle = "", cc = null,
            tier = "free", proto = if (proto == "https") "http" else proto, host = host, port = port,
            username = u?.let(::unescape), password = p?.let(::unescape), network = "tcp", tls = if (proto == "https") "tls" else null,
            supportsUdp = false, raw = line,
        )
    }

    /**
     * `ss://` userinfo is either base64(`method:password`) (SIP002) or the literal `method:password`.
     * Null when neither gives a cipher we can dial. This exists because a UUID-style userinfo decodes to
     * garbage bytes - the server used to publish those as "grade B, 4ms, alive" nodes nobody could
     * connect to, and a phone has even less business trying.
     */
    fun ssCredentials(cred: String): Pair<String, String>? {
        if (cred.isBlank()) return null
        val direct = cred.split(':', limit = 2)
        if (direct.size == 2 && direct[0].trim().lowercase(Locale.ROOT) in SS_METHODS) {
            val password = direct[1]
            if (password.isBlank() || password.any { it.code < 0x20 || it.code == 0x7F }) return null
            return direct[0].trim().lowercase(Locale.ROOT) to password
        }
        val decoded = decodeBase64(cred) ?: return null
        val parts = decoded.split(':', limit = 2)
        if (parts.size != 2) return null
        val method = parts[0].trim().lowercase(Locale.ROOT)
        if (method !in SS_METHODS) return null
        val password = parts[1].trim()
        if (password.isEmpty() || password.any { it.code < 0x20 || it.code == 0x7F }) return null
        return method to password
    }

    /** Free-list JSON (monosans/jetkai): `ip`+`port`, sometimes with `user`/`password` and a country. */
    private fun jsonNodes(text: String, maxNodes: Int): List<FeedNode>? {
        val root = runCatching { MiniJson.parse(text) }.getOrNull() ?: return null
        val arr = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["servers"] ?: root["proxies"] ?: root["data"]) as? List<*> ?: return null
            else -> return null
        }
        val out = ArrayList<FeedNode>(arr.size)
        for (row in arr) {
            val o = row as? Map<*, *> ?: continue
            val host = (o["ip"] ?: o["host"] ?: o["server"] ?: o["address"])?.toString()?.ifBlank { null } ?: continue
            val port = o["port"].toString().trim('"').toIntOrNull() ?: continue
            if (!isPublicAddress(host) || port !in 1..65535) continue
            val user = o["user"]?.toString()?.ifBlank { null } ?: o["username"]?.toString()?.ifBlank { null }
            val pass = o["pass"]?.toString()?.ifBlank { null } ?: o["password"]?.toString()?.ifBlank { null }
            val proto = when {
                user != null -> "http"
                else -> o["protocol"]?.toString()?.lowercase(Locale.ROOT)?.ifBlank { null } ?: "socks5"
            }
            if (proto !in setOf("http", "socks5")) continue
            out += FeedNode(
                id = id(proto, host, port, user, pass), slot = 0, name = "", subtitle = "",
                cc = (o["country_code"] ?: o["country_code_1"] ?: o["country_code_2"])?.toString()
                    ?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 },
                tier = "free", proto = proto, host = host, port = port,
                username = user, password = pass, network = "tcp", tls = null,
                supportsUdp = false, raw = "$proto://$host:$port",
            )
            if (out.size >= maxNodes) break
        }
        return out.ifEmpty { null }
    }

    /** Server's `free.grades`, minus reliability: a phone has no multi-day ledger to average. */
    fun grade(latencyMs: Long?): String = when {
        latencyMs == null || latencyMs < 0 -> "D"
        latencyMs <= 400 -> "A"
        latencyMs <= 1000 -> "B"
        latencyMs <= 2200 -> "C"
        else -> "D"
    }

    /**
     * Replace whatever the vendor called the node with our brand + the country it sits in. A free list
     * labels rows "💂Germ-656 | 0.3Mbps | Telecom"; a paid panel says "SomeNet VIP 4". The second is a
     * commercial relationship this product must not surface, so the rule is the server's rule: keep a
     * country, drop the name.
     */
    fun mask(n: FeedNode, brand: String): FeedNode {
        val cc = n.cc ?: ccFrom(n.raw.orEmpty().substringAfterLast('#', ""))
        val country = cc?.let { COUNTRIES[it.lowercase(Locale.ROOT)] }
        val bits = listOfNotNull(country, n.proto, n.port.toString()).joinToString(" · ")
        return n.copy(
            name = brand,
            subtitle = bits,
            cc = cc,
            grade = n.grade.ifBlank { "D" },
        )
    }

    /** Flag emoji, a `DE`-style code, or a country word in the remark -> a 2-letter code. Nothing else survives. */
    fun ccFrom(remark: String): String? {
        if (remark.isBlank()) return null
        // Regional indicators are surrogate *pairs* on the JVM: the `code` of one is 0xD83C.., never
        // 0x1F1E6..0x1F1FF - so a `filter { it.code in ... }` over chars silently matches nothing and
        // every flag in every free list is invisible. Assemble the code points, and demand the two
        // indicators be adjacent, exactly like Country.php's `[\x{1F1E6}-\x{1F1FF}]{2}`.
        var i = 0
        while (i + 3 < remark.length) {
            val hi = remark[i]
            val lo = remark[i + 1]
            if (hi.isHighSurrogate() && lo.isLowSurrogate()) {
                val first = Character.toCodePoint(hi, lo)
                val hi2 = remark[i + 2]
                val lo2 = remark[i + 3]
                if (hi2.isHighSurrogate() && lo2.isLowSurrogate()) {
                    val second = Character.toCodePoint(hi2, lo2)
                    if (first in 0x1F1E6..0x1F1FF && second in 0x1F1E6..0x1F1FF) {
                        return "" + ('A' + (first - 0x1F1E6)) + ('A' + (second - 0x1F1E6))
                    }
                }
            }
            i++
        }
        val upper = remark.uppercase(Locale.ROOT)
        Regex("""(?<![A-Z])([A-Z]{2})(?![A-Z])""").findAll(upper).firstOrNull { it.groupValues[1] in CC_SET }
            ?.let { return it.groupValues[1] }
        val lower = remark.lowercase(Locale.ROOT)
        return COUNTRIES.entries.firstOrNull { lower.contains(it.value) }?.key?.uppercase(Locale.ROOT)
    }

    /** Host a phone should not even dial: loopback, LAN, CGNAT, link-local, multicast, reserved. */
    fun isPublicAddress(host: String): Boolean {
        val h = host.trim().trim('[', ']')
        if (h.isBlank()) return false
        // IPv6 literals are welcome exactly when globally routable (IpFamily owns the ranges);
        // a hostname never reaches the literal check, so no DNS lookup can hide in here.
        if (h.contains(':')) return IpFamily.isGlobalIpv6Literal(h)
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) {
            val octets = parts.map { it.toInt() }
            if (octets.any { it !in 0..255 }) return false
            val a = octets[0]; val b = octets[1]
            if (a in listOf(0, 10, 127)) return false
            if (a == 100 && b in 64..127) return false                 // carrier-grade NAT
            if (a == 169 && b == 254) return false                     // link-local
            if (a == 172 && b in 16..31) return false
            if (a == 192 && b == 168) return false
            if (a == 198 && (b == 18 || b == 19)) return false
            if (a == 8 && b == 8 && octets[2] == 8 && octets[3] == 8) return false   // level3 DNS, a probe magnet
            if (a >= 224) return false                                  // multicast / reserved
            return true
        }
        if (h.equals("localhost", ignoreCase = true) || !h.contains('.')) return false
        return h.length >= 4 && h.indexOf('.') in 1 until h.length - 1
    }

    /** Short, stable, and derived from what makes the node *this* node (same idea as the server's ids). */
    fun id(proto: String, host: String, port: Int, secret: String?, extra: String?): String {
        val src = listOf(proto, host, port.toString(), secret ?: "", extra ?: "").joinToString("|")
        var h = -0x7f0abb17                    // FNV-1a 32, as an Int
        for (c in src) {
            h = h xor c.code
            h *= 0x01000193
        }
        val tail = src.hashCode()
        // Padded, not toHexString(): a small hash formats to three or four characters, and an id whose
        // length depends on its value is the kind of thing that surprises a UI that truncates it.
        return (String.format(Locale.US, "%08x", h) + String.format(Locale.US, "%08x", tail)).take(12)
    }

    fun parseQuery(q: String): Map<String, String> {
        if (q.isBlank()) return emptyMap()
        val out = HashMap<String, String>()
        q.split('&').forEach { pair ->
            if (pair.isNotEmpty()) {
                val k = pair.substringBefore('=').lowercase(Locale.ROOT)
                val v = pair.substringAfter('=', "")
                if (k.isNotBlank() && !out.containsKey(k)) out[k] = v
            }
        }
        return out
    }

    fun unescape(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    /** Lenient base64: URL-safe alphabet, missing padding, and a refusal when it is not base64 at all. */
    fun decodeBase64(s: String): String? {
        val t = s.trim().replace('-', '+').replace('_', '/')
        if (t.length < 8 || t.any { !BASE64_CHARS.contains(it) }) return null
        val padded = t.replace("\n", "").replace("\r", "")
        val withPad = padded + "=".repeat((4 - padded.length % 4) % 4)
        return runCatching { String(java.util.Base64.getDecoder().decode(withPad), Charsets.UTF_8) }.getOrNull()
    }

    /**
     * Cap a list without letting one duplicated endpoint dominate it. Two credentials/configs per
     * endpoint are retained: collapsing solely by host:port discarded a working UUID whenever a stale
     * UUID happened to occur one line earlier, while keeping every variant lets noisy subscription
     * dumps starve every other server.
     */
    fun dedupe(nodes: List<FeedNode>, max: Int = 120): List<FeedNode> {
        val seenIds = HashSet<String>(nodes.size)
        val endpointCounts = HashMap<String, Int>()
        val out = ArrayList<FeedNode>(minOf(max, nodes.size))
        for (n in nodes) {
            if (!seenIds.add(n.id)) continue
            val endpoint = n.proto + "|" + n.host + ":" + n.port
            val count = endpointCounts[endpoint] ?: 0
            if (count >= 2) continue
            endpointCounts[endpoint] = count + 1
            out += n
            if (out.size >= max) break
        }
        return out
    }

    private val COUNTRIES: Map<String, String> = mapOf(
        "de" to "germany", "fr" to "france", "nl" to "netherlands", "se" to "sweden", "fi" to "finland",
        "no" to "norway", "dk" to "denmark", "gb" to "england", "uk" to "england", "us" to "america",
        "ca" to "canada", "tr" to "turkey", "ae" to "dubai", "sg" to "singapore", "jp" to "japan",
        "hk" to "hongkong", "kr" to "korea", "in" to "india", "au" to "australia", "ru" to "russia",
        "ua" to "ukraine", "pl" to "poland", "it" to "italy", "es" to "spain", "pt" to "portugal",
        "at" to "austria", "ch" to "switzerland", "be" to "belgium", "ro" to "romania", "hu" to "hungary",
        "cz" to "czech", "gr" to "greece", "lv" to "latvia", "lt" to "lithuania", "ee" to "estonia",
        "ir" to "iran", "cn" to "china", "tw" to "taiwan", "th" to "thailand", "my" to "malaysia",
        "za" to "southafrica", "br" to "brazil", "ar" to "argentina", "md" to "moldova", "lu" to "luxembourg",
        "bg" to "bulgaria", "rs" to "serbia", "sk" to "slovakia", "si" to "slovenia", "ie" to "ireland",
    )
    private val CC_SET: Set<String> = COUNTRIES.keys.map { it.uppercase(Locale.ROOT) }.toSet()

    /**
     * A deliberately tiny JSON reader for subscription payloads (an array of links, {"servers":[…]},
     * one base64'd vmess object). Hand-rolled rather than org.json because org.json is an Android stub in
     * JVM tests - it returns 0 for everything, so any logic behind it is untestable where we test.
     */
    internal object MiniJson {
        fun parse(text: String): Any? = Parser(text).read()

        private class Parser(private val s: String) {
            private var i = 0

            fun read(): Any? {
                skip()
                return when (peek()) {
                    '{' -> obj()
                    '[' -> arr()
                    '"' -> str()
                    't' -> { i += 4; true }
                    'f' -> { i += 5; false }
                    'n' -> { i += 4; null }
                    else -> num()
                }
            }

            private fun peek(): Char = if (i < s.length) s[i] else ' '
            private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }

            private fun obj(): Map<String, Any?> {
                val m = LinkedHashMap<String, Any?>()
                i++
                skip()
                if (peek() == '}') { i++; return m }
                while (i < s.length) {
                    skip()
                    if (peek() != '"') return m
                    val k = str()
                    skip()
                    if (peek() == ':') i++
                    m[k] = read()
                    skip()
                    when (peek()) {
                        ',' -> i++
                        '}' -> { i++; return m }
                        else -> return m
                    }
                }
                return m
            }

            private fun arr(): List<Any?> {
                val a = ArrayList<Any?>()
                i++
                skip()
                if (peek() == ']') { i++; return a }
                while (i < s.length) {
                    a += read()
                    skip()
                    when (peek()) {
                        ',' -> i++
                        ']' -> { i++; return a }
                        else -> return a
                    }
                }
                return a
            }

            private fun str(): String {
                skip()
                if (peek() != '"') return ""
                i++
                val sb = StringBuilder()
                while (i < s.length) {
                    val c = s[i++]
                    if (c == '"') break
                    if (c == '\\' && i < s.length) {
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(i, minOf(i + 4, s.length))
                                i += hex.length
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: '?')
                            }
                            else -> sb.append(e)
                        }
                    } else sb.append(c)
                }
                return sb.toString()
            }

            private fun num(): Any {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] in ".-+eE")) i++
                val t = s.substring(start, i)
                return t.toLongOrNull() ?: t.toDoubleOrNull() ?: t
            }
        }
    }
}
