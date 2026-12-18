package ir.meelano.vpn.data

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionQualityTest {
    @Test fun establishedReliabilityBeatsFastUnreliablePath() {
        assertTrue(ConnectionQuality.score(.95f, 40, 250) > ConnectionQuality.score(.1f, 40, 20))
    }
    @Test fun singleLuckyObservationDoesNotOverwhelmEstablishedHistory() {
        assertTrue(ConnectionQuality.score(.8f, 40, 120) > ConnectionQuality.score(1f, 1, 100))
    }
    @Test fun advertisedReliabilityIsNotTreatedAsLocalTunnelHistory() {
        val unknown = FeedNode(id = "abcdef123456", reliability = 0f, samples = 0, latencyMs = 100)
        val advertised = unknown.copy(reliability = 1f, samples = 100)
        assertEquals(ConnectionQuality.scoreFor(unknown), ConnectionQuality.scoreFor(advertised), 0.0)
        val ledger = NodeHealthLedger()
        repeat(20) { ledger.record(unknown.id, true, 100, System.currentTimeMillis()) }
        assertTrue(ConnectionQuality.scoreFor(ledger.enrich(unknown)) > ConnectionQuality.scoreFor(unknown))
    }
    @Test fun invalidValuesStayFinite() {
        assertTrue(ConnectionQuality.score(Float.NaN, -1, -5).isFinite())
    }
}
