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

    @Test fun dnsEvidenceIsScopedToTheMeasuredExit() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        AdaptiveRoutes.chooseDns(mapOf("google" to 20L), 10, token, "exit-a")
        assertEquals("google", AdaptiveRoutes.dnsProvider("auto", 11, "exit-a"))
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 11, "exit-b"))
        assertNull(AdaptiveRoutes.chooseDns(mapOf("cloudflare" to 1L), 9, token, "exit-a"))
        assertEquals("google", AdaptiveRoutes.dnsProvider("auto", 11, "exit-a"))
    }
    @Test fun freshOutcomeDoesNotRenewExpiredProtocolFailures() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        repeat(3) { AdaptiveRoutes.record(a.copy(id = "node-$it-abc"), false, it.toLong(), token) }
        AdaptiveRoutes.record(a, false, 300003, token)
        assertEquals(listOf(a, b), AdaptiveRoutes.order(listOf(a, b), 300003))
    }
    @Test fun successRestoresFamilyAndOldCallbacksCannotOverrideIt() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        repeat(4) { AdaptiveRoutes.record(a.copy(id = "node-$it-abc"), false, it.toLong(), token) }
        AdaptiveRoutes.record(a, true, 10, token)
        AdaptiveRoutes.record(a, false, 5, token)
        assertEquals(listOf(a, b), AdaptiveRoutes.order(listOf(a, b), 11))
    }
    @Test fun exactTwentyPercentImprovementMeetsSwitchThreshold() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        AdaptiveRoutes.recordDns("google", 0, token)
        assertEquals("cloudflare", AdaptiveRoutes.chooseDns(mapOf("google" to 100L, "cloudflare" to 80L), 1, token))
    }

    @Test fun failedWindowClearsWinnerAndRejectsOlderSuccess() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        AdaptiveRoutes.chooseDns(mapOf("google" to 20L), 10, token, "a")
        AdaptiveRoutes.chooseDns(mapOf("cloudflare" to 10L), 10, token, "b")
        assertNull(AdaptiveRoutes.chooseDns(emptyMap(), 20, token, "a"))
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 21, "a"))
        assertNull(AdaptiveRoutes.chooseDns(mapOf("google" to 1L), 15, token, "a"))
        assertEquals("auto", AdaptiveRoutes.dnsProvider("auto", 21, "a"))
        assertEquals("cloudflare", AdaptiveRoutes.dnsProvider("auto", 21, "b"))
    }
    @Test fun tiesDoNotDependOnMapInsertionOrder() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        val first = AdaptiveRoutes.chooseDns(linkedMapOf("google" to 20L, "cloudflare" to 20L), 1, token, "a")
        val second = AdaptiveRoutes.chooseDns(linkedMapOf("cloudflare" to 20L, "google" to 20L), 1, token, "b")
        assertEquals(first, second)
    }
    @Test fun onlyAvailableValidResolverWinsRegardlessOfIncumbent() {
        AdaptiveRoutes.clear()
        val token = AdaptiveRoutes.token()
        AdaptiveRoutes.recordDns("google", 1, token)
        assertEquals("cloudflare", AdaptiveRoutes.chooseDns(mapOf("google" to -1L, "cloudflare" to 200L), 2, token))
    }

    @Test fun localSetupFailuresDoNotTeachProtocolHealth() {
        for (reason in listOf(null, "permission_required", "establish_returned_null", "invalid_profile", "health_probe_failed")) {
            assertFalse(AdaptiveRoutes.isProtocolEvidence(false, reason))
        }
        assertTrue(AdaptiveRoutes.isProtocolEvidence(true, null))
        assertTrue(AdaptiveRoutes.isProtocolEvidence(false, "no_internet_through_tunnel:timeout"))
        assertTrue(AdaptiveRoutes.isProtocolEvidence(false, "unexpected_status:http_403"))
    }

}
