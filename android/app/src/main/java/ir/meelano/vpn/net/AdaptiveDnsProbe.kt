package ir.meelano.vpn.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Two bounded wire-format DoH checks through the current TUN; no protect(), redirects or direct fallback. */
class AdaptiveDnsProbe {
    private val client = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        // Compare fresh TLS connections rather than a warm connection versus a cold one.
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS)).connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS).callTimeout(2500, TimeUnit.MILLISECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()

    suspend fun measure(provider: String): Long? {
        val address = when (provider) {
            "cloudflare" -> "https://1.1.1.1/dns-query"
            "google" -> "https://8.8.8.8/dns-query"
            else -> return null
        }
        val id = java.security.SecureRandom().nextInt(65536)
        val query = query(id)
        val request = Request.Builder().url(address).header("Accept", "application/dns-message")
            .header("Cache-Control", "no-store").post(query.toRequestBody("application/dns-message".toMediaType())).build()
        val start = android.os.SystemClock.elapsedRealtime()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { continuation.resume(null) }
                override fun onResponse(call: Call, response: Response) {
                    val valid = try {
                        response.use {
                            val body = it.body
                            if (it.code != 200 || body == null || body.contentType()?.toString()?.substringBefore(';') != "application/dns-message") false
                            else {
                                val source = body.source()
                                // Read at most one bounded DNS message, never an unbounded HTTP body.
                                val buffer = okio.Buffer()
                                var remaining = 4097L
                                while (remaining > 0) {
                                    val n = source.read(buffer, remaining)
                                    if (n == -1L) break
                                    remaining -= n
                                }
                                val result = buffer.readByteArray()
                                result.size <= 4096 && validAnswer(result, query)
                            }
                        }
                    } catch (_: Exception) { false }
                    continuation.resume(if (valid) android.os.SystemClock.elapsedRealtime() - start else null)
                }
            })
        }
    }

    companion object {
        internal fun query(id: Int): ByteArray = byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
            byteArrayOf(8) + "ipv4only".toByteArray(Charsets.US_ASCII) + byteArrayOf(4) +
            "arpa".toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 0, 1, 0, 1)

        /** Strict known-name answer: unsupported DNS layouts are unknown, never success. */
        internal fun validAnswer(bytes: ByteArray, query: ByteArray): Boolean {
            fun u(i: Int) = bytes[i].toInt() and 255
            fun word(i: Int) = (u(i) shl 8) or u(i + 1)
            if (bytes.size < query.size || bytes[0] != query[0] || bytes[1] != query[1]) return false
            if (u(2) and 0xFA != 0x80 || u(3) and 0x4F != 0 || word(4) != 1 || word(6) !in 1..32) return false
            if (!bytes.copyOfRange(12, query.size).contentEquals(query.copyOfRange(12, query.size))) return false
            fun name(start: Int): Pair<String, Int>? {
                var p = start
                var end = -1
                var total = 0
                val labels = mutableListOf<String>()
                val visited = mutableSetOf<Int>()
                repeat(128) {
                    if (p >= bytes.size || !visited.add(p)) return null
                    val length = u(p)
                    if (length and 0xC0 == 0xC0) {
                        if (p + 1 >= bytes.size) return null
                        val target = ((length and 63) shl 8) or u(p + 1)
                        if (target < 12 || target >= p) return null
                        if (end == -1) end = p + 2
                        p = target
                    } else {
                        if (length > 63 || p + 1 + length > bytes.size) return null
                        p++
                        if (length == 0) return labels.joinToString(".") to if (end == -1) p else end
                        total += length + 1
                        if (total > 254) return null
                        labels += String(bytes, p, length, Charsets.US_ASCII).lowercase(java.util.Locale.ROOT)
                        p += length
                    }
                }
                return null
            }
            var p = query.size
            var found = false
            val answers = word(6)
            val records = answers + word(8) + word(10)
            if (records > 64) return false
            repeat(records) { index ->
                val owner = name(p) ?: return false
                p = owner.second
                if (p + 10 > bytes.size) return false
                val type = word(p); val klass = word(p + 2); val length = word(p + 8)
                p += 10
                if (p + length > bytes.size) return false
                if (index < answers && owner.first == "ipv4only.arpa" && type == 1 && klass == 1) {
                    if (length != 4 || u(p) != 192 || u(p + 1) != 0 || u(p + 2) != 0 ||
                        u(p + 3) !in 170..171) return false
                    found = true
                }
                p += length
            }
            return found && p == bytes.size
        }
    }
}
