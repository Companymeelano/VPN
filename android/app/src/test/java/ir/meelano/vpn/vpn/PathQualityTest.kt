package ir.meelano.vpn.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PathQualityTest {
    private fun result(cf: Int?, ms: Long, google: Int? = null) = TunnelProbe.classify(listOf(
        TunnelProbe.Check("cloudflare", cf, ms), TunnelProbe.Check("google", google, 4),
        TunnelProbe.Check("gstatic", null, 4),
    ))
    @Test fun variationUsesSameEndpointAndFailuresAreRoundBased() {
        val t = PathQualityTracker()
        assertNull(t.add(result(204, 100)).variationMs)
        val missing = t.add(result(null, 1, 204)) // Different endpoint is not comparable latency.
        assertNull(missing.latencyMs)
        val q = t.add(result(204, 160))
        assertEquals(60L, q.variationMs!!)
        assertEquals(0, q.failedRounds)
        val failed = t.add(result(null, 1))
        assertEquals(25, failed.failurePercent!!)
    }
    @Test fun boundedAndReset() {
        val t = PathQualityTracker(2)
        t.add(result(null, 1)); t.add(result(204, 10)); val q = t.add(result(204, 20))
        assertEquals(2, q.rounds)
        assertEquals(0, q.failedRounds)
        t.clear()
        assertEquals(1, t.add(result(204, 15)).rounds)
    }
}
