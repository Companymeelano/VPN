package ir.meelano.vpn.vpn

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.selects.onAwait
import kotlinx.coroutines.selects.select
import okhttp3.CacheControl
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Proof that packets crossed the Android TUN and the selected outbound, not merely that Xray parsed a
 * profile. These requests intentionally run in the VPN app process without VpnService.protect(); the
 * core's own remote sockets are protected by XrayBridge, while these probe sockets must enter the TUN.
 *
 * The verdict is two-tiered, and the split is the lesson of the Irancell field report:
 *  - [Result.clean]  - every platform answered exactly as expected. The best grade a node can get.
 *  - [Result.usable] - at least one connectivity endpoint answered as expected, even if other
 *    endpoints are slow, blocked at this exit, or dropped a probe to mobile jitter.
 *
 * Connect/health decisions gate on *usable*; *clean* only ranks. The previous rule - all three
 * endpoints or failure, re-checked every health interval - meant one slow `generate_204` on a
 * jittery carrier could reject a healthy tunnel at connect time and then keep killing it every
 * minute after. That is indistinguishable, in user reports, from "it only connects sometimes".
 */
class TunnelProbe(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build(),
) {
    data class Endpoint(val id: String, val url: String, val expectedStatus: Int = 204)
    data class Check(val id: String, val status: Int?, val latencyMs: Long, val error: String? = null) {
        val reached: Boolean get() = status != null
    }

    data class Result(val checks: List<Check>, val measurementGeneration: Long? = null) {
        private fun ok(id: String): Boolean {
            val endpoint = ENDPOINTS.first { it.id == id }
            return checks.firstOrNull { it.id == id }?.status == endpoint.expectedStatus
        }

        val cloudflareOk: Boolean get() = ok("cloudflare")
        val googleOk: Boolean get() = ok("google")
        val gstaticOk: Boolean get() = ok("gstatic")
        val internet: Boolean get() = checks.any { it.reached }
        val complete: Boolean get() = checks.size == ENDPOINTS.size
        val clean: Boolean get() = complete && cloudflareOk && googleOk && gstaticOk
        // In the quick initial proof, absent checks mean "not awaited", not "blocked".
        val platformBlocked: Boolean get() = complete && cloudflareOk && (!googleOk || !gstaticOk)

        /** How many endpoints returned their exact expected status. */
        val okCount: Int get() = ENDPOINTS.count { ok(it.id) }

        /**
         * Any expected connectivity response proves more than a process or TCP-only check.
         * Accept one to tolerate blocked probe services; wrong HTTP statuses never count.
         */
        val usable: Boolean get() = okCount >= 1

        /**
         * A response from a captive portal or interceptor is not proof of a working tunnel.
         * Require at least one expected 204, including Google or gstatic when Cloudflare is blocked.
         */
        val dead: Boolean get() = !usable

        /** Safe, bounded failure categories only: no exception messages, domains or addresses. */
        val failureSummary: String get() = checks.map { check ->
            when {
                check.status != null -> "http_${check.status.coerceIn(100, 599)}"
                check.error == "UnknownHostException" -> "dns"
                check.error == "SocketTimeoutException" || check.error == "InterruptedIOException" -> "timeout"
                check.error == "SSLHandshakeException" || check.error == "SSLException" || check.error == "SSLPeerUnverifiedException" -> "tls"
                check.error == "ConnectException" || check.error == "NoRouteToHostException" -> "connect"
                else -> "io"
            }
        }.sorted().joinToString(",")

        /**
         * Median successful-check latency. The old "slowest check" punished a node for its one
         * unlucky endpoint and overwrote a genuinely fast path in the health ledger.
         */
        val latencyMs: Long
            get() {
                val good = ENDPOINTS.mapNotNull { e ->
                    checks.firstOrNull { c -> c.id == e.id && c.status == e.expectedStatus }?.latencyMs
                }.sorted()
                val pool = good.ifEmpty { checks.filter { it.status != null }.map { it.latencyMs }.sorted() }
                return if (pool.isEmpty()) 0L else pool[pool.size / 2]
            }
        val reason: String
            get() = when {
                clean -> "clean"
                platformBlocked -> "platform_blocked"
                usable -> "partial"
                internet -> "unexpected_status"
                else -> "no_internet_through_tunnel"
            }
    }

    /** Full fan-out used by periodic health scoring; every endpoint contributes when it can. */
    suspend fun run(): Result = coroutineScope {
        val checks = ENDPOINTS.map { endpoint -> async { check(endpoint) } }.map { it.await() }
        classify(checks)
    }

    /**
     * Fast initial-connect proof: as soon as any independent HTTPS endpoint returns its exact
     * expected response, the tunnel is usable and we can stop waiting on blocked/slow probes.
     * Losing calls are cancelled at the OkHttp Call itself, not just abandoned coroutine jobs.
     * Periodic health still uses [run] to gather a complete quality snapshot.
     */
    suspend fun runUntilUsable(): Result {
        val finished = HashMap<String, Check>()
        val proof = kotlinx.coroutines.withTimeoutOrNull(CONNECT_PROOF_BUDGET_MS) {
            coroutineScope {
                val pending = ENDPOINTS.associate { it.id to async { check(it) } }.toMutableMap()
                while (pending.isNotEmpty()) {
                    val completed = select<Pair<String, Check>> {
                        pending.forEach { (id, deferred) -> deferred.onAwait { id to it } }
                    }
                    pending.remove(completed.first)
                    finished[completed.first] = completed.second
                    val endpoint = ENDPOINTS.first { it.id == completed.first }
                    if (completed.second.status == endpoint.expectedStatus) {
                        pending.values.forEach { it.cancel() }
                        return@coroutineScope classify(ENDPOINTS.mapNotNull { finished[it.id] })
                    }
                }
                classify(ENDPOINTS.mapNotNull { finished[it.id] })
            }
        }
        // A completely silent pool cannot hold each candidate for two full callTimeouts.
        // Calls are cancellable, so the deadline stops their sockets before failover begins.
        return proof ?: classify(ENDPOINTS.mapNotNull { finished[it.id] })
    }

    /**
     * One endpoint, up to two attempts with a short breath between them.
     *
     * This is the retry the orchestrator's contract always claimed ("the probe itself retries
     * inside TunnelProbe") but the code never did — one dropped SYN on a just-born tunnel (radio
     * still ramping, DNS still cold) failed the whole connect and sent the walk to the next
     * candidate. A successful second attempt reports *its own* latency, never the sum.
     */
    private suspend fun check(endpoint: Endpoint): Check {
        val first = tryOnce(endpoint)
        if (first.status != null) return first
        delay(RETRY_GAP_MS)
        return tryOnce(endpoint)
    }

    private suspend fun tryOnce(endpoint: Endpoint): Check = suspendCancellableCoroutine { continuation ->
        val started = System.nanoTime()
        val request = Request.Builder()
            .url(endpoint.url)
            .get()
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Connection", "close")
            .build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: okhttp3.Call, error: IOException) {
                if (continuation.isActive) {
                    continuation.resume(Check(endpoint.id, null, elapsedMs(started), error.javaClass.simpleName.ifBlank { "io_error" }))
                }
            }

            override fun onResponse(call: okhttp3.Call, response: Response) {
                response.use {
                    if (continuation.isActive) {
                        continuation.resume(Check(endpoint.id, response.code, elapsedMs(started)))
                    }
                }
            }
        })
    }

    companion object {
        val ENDPOINTS = listOf(
            Endpoint("cloudflare", "https://cp.cloudflare.com/generate_204"),
            Endpoint("google", "https://www.google.com/generate_204"),
            Endpoint("gstatic", "https://connectivitycheck.gstatic.com/generate_204"),
        )

        fun classify(checks: List<Check>): Result = Result(checks)
        private fun elapsedMs(started: Long): Long = (System.nanoTime() - started) / 1_000_000L

        /** Bound one candidate's initial proof before the orchestrator tries its next candidate. */
        private const val CONNECT_PROOF_BUDGET_MS = 8_000L
        /** Breath between the two attempts: long enough for a retransmit, short enough to stay invisible. */
        private const val RETRY_GAP_MS = 700L
    }
}
