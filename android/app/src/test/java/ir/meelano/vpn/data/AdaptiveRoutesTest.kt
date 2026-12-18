package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class AdaptiveRoutesTest {
    private val a = FeedNode(id = "aaaaaaaaaaaa", proto = "vless")
    private val b = FeedNode(id = "bbbbbbbbbbbb", proto = "trojan")
    @Test fun oneBadNodeCannotCondemnProtocol() {
        AdaptiveRoutes.clear()
        repeat(4) { AdaptiveRoutes.record(a, false, it.toLong(), AdaptiveRoutes.token()) }
        assertEquals(listOf(a, b), AdaptiveRoutes.order(listOf(a, b), 10))
    }
    @Test fun repeatedFailuresAcrossNodesDemoteOnlyTheirFamily() {
        AdaptiveRoutes.clear()
        repeat(4) { AdaptiveRoutes.record(if (it % 2 == 0) a else a.copy(id = "cccccccccccc"),
            false, it.toLong(), AdaptiveRoutes.token()) }
        assertEquals(listOf(b, a), AdaptiveRoutes.order(listOf(a, b), 10))
        assertEquals(listOf(a, b), AdaptiveRoutes.order(listOf(a, b), 300004))
    }
    @Test fun networkGenerationRejectsOldObservationsAndDnsExpires() {
        AdaptiveRoutes.clear()
        val old = AdaptiveRoutes.token()
        AdaptiveRoutes.clear()
        AdaptiveRoutes.recordDns("google", 10, old)
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 10))
        AdaptiveRoutes.recordDns("google", 10, AdaptiveRoutes.token())
        assertEquals("google", AdaptiveRoutes.dnsProvider("auto", 10))
        assertEquals("cloudflare", AdaptiveRoutes.dnsProvider("cloudflare", 10))
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 120011))
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 9))
    }
    @Test fun dnsHysteresisAvoidsSwitchingOnSmallTimingNoise() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        AdaptiveRoutes.recordDns("google", 0, token)
        assertEquals("google", AdaptiveRoutes.chooseDns(mapOf("google" to 100L, "cloudflare" to 95L), 1, token))
        assertEquals("cloudflare", AdaptiveRoutes.chooseDns(mapOf("google" to 100L, "cloudflare" to 70L), 2, token))
        assertNull(AdaptiveRoutes.chooseDns(emptyMap(), 3, token))
    }

}
