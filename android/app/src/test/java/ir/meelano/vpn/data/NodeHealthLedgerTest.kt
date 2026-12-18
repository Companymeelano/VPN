package ir.meelano.vpn.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class NodeHealthLedgerTest {

    @Test
    fun historySurvivesRoundTripAndFailureStreakAffectsPenalty() {
        val now = 1_800_000_000_000L
        val ledger = NodeHealthLedger()
        ledger.record("abcdef123456", true, 100, now)
        ledger.record("abcdef123456", true, 300, now + 1)
        ledger.record("abcdef123456", false, 0, now + 2)
        ledger.record("abcdef123456", false, 0, now + 3)

        val restored = NodeHealthLedger()
        restored.restore(ledger.encode())
        val entry = restored.get("abcdef123456")!!
        assertEquals(2, entry.successes)
        assertEquals(2, entry.failures)
        assertEquals(2, entry.consecutiveFailures)
        assertTrue(entry.averageLatencyMs in 100..300)
        assertEquals(2, restored.penalty("abcdef123456", now + 4))
    }

    @Test
    fun oneLuckySuccessDoesNotClaimPerfectLongTermReliability() {
        val ledger = NodeHealthLedger()
        ledger.record("abcdef123456", true, 120, 10)
        val score = ledger.get("abcdef123456")!!.score
        assertTrue(score > 0.6f)
        assertTrue(score < 1f)
    }

    @Test
    fun fileIsBoundedAndMalformedRowsAreIgnored() {
        val ledger = NodeHealthLedger(maxEntries = 2)
        ledger.restore(
            "bad row\n" +
                "abcdef123456\t1\t0\t100\t0\t1\n" +
                "abcdef123457\t1\t0\t100\t0\t2\n" +
                "abcdef123458\t1\t0\t100\t0\t3"
        )
        assertEquals(2, ledger.size())
        assertTrue(ledger.get("abcdef123458") != null)
    }
    @Test
    fun oldAndFutureHistoryAreNotTreatedAsCurrent() {
        val ledger = NodeHealthLedger()
        val node = FeedNode(id = "ABCDEF123456")
        val now = 1_800_000_000_000L
        ledger.record(node.id, false, 0, now)
        assertEquals(1, ledger.penalty(node.id, now))
        val observed = ledger.enrich(node, now)
        assertEquals(1, observed.tunnelSamples)
        assertEquals(
            ConnectionQuality.scoreFor(node, now + NodeHealthLedger.MAX_AGE_MS + 1),
            ConnectionQuality.scoreFor(observed.copy(latencyMs = null), now + NodeHealthLedger.MAX_AGE_MS + 1), 0.0,
        )
        assertNull(ledger.enrich(node, now + NodeHealthLedger.MAX_AGE_MS + 1).tunnelReliability)
        assertEquals(0, ledger.penalty(node.id, now - 1))
        assertNull(ledger.enrich(node, now - 1).tunnelReliability)
        ledger.record(node.id, true, 50, now + NodeHealthLedger.MAX_AGE_MS + 1)
        assertEquals(1, ledger.get(node.id)!!.samples)
        assertEquals(0, ledger.get(node.id)!!.failures)
    }

    @Test
    fun latencyInputIsBoundedAndIdsAreCaseInsensitive() {
        val ledger = NodeHealthLedger()
        ledger.record("ABCDEF123456", true, Long.MAX_VALUE, 100)
        ledger.record("abcdef123456", true, Long.MAX_VALUE, 101)
        assertEquals(2, ledger.get("ABCDEF123456")!!.samples)
        assertEquals(120_000L, ledger.get("abcdef123456")!!.averageLatencyMs)
    }
    @Test
    fun tunnelLatencyExpiresWithoutContaminatingScanLatency() {
        val now = 1_800_000_000_000L
        val ledger = NodeHealthLedger()
        val node = FeedNode(id = "abcdef123456")
        ledger.record(node.id, true, 75, now)
        val observed = ledger.enrich(node, now)
        assertNull(observed.latencyMs)
        assertEquals(75L, observed.tunnelLatencyMs)
        val expiredAt = now + NodeHealthLedger.MAX_AGE_MS + 1
        assertEquals(ConnectionQuality.scoreFor(node, expiredAt),
            ConnectionQuality.scoreFor(observed, expiredAt), 0.0)
        assertNull(ledger.enrich(observed, expiredAt).tunnelLatencyMs)
        val scanned = ledger.enrich(node.copy(latencyMs = 220), now)
        assertEquals(220L, scanned.latencyMs)
        assertEquals(220L, ledger.enrich(scanned, expiredAt).latencyMs)
    }

}
