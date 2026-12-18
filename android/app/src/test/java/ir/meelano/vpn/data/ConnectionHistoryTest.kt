package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class ConnectionHistoryTest {
    @Test fun boundedOrderedRoundTripContainsNoFreeFormServerData() {
        val history = ConnectionHistory(maxEvents = 3)
        assertTrue(history.add("node-0001", true, 42, 100))
        assertTrue(history.add("node-0002", false, 50, 200)) // failed latency is discarded
        assertTrue(history.add("node-0003", true, null, 300))
        assertTrue(history.add("node-0004", true, 120_001, 400)) // out-of-range values are discarded
        val encoded = history.encode()
        assertFalse(encoded.contains("example.com"))
        assertFalse(encoded.contains("host"))
        val restored = ConnectionHistory(maxEvents = 3).apply { restore(encoded, 500) }
        assertEquals(listOf("node-0002", "node-0003", "node-0004"), restored.snapshot(500).map { it.nodeId })
        assertNull(restored.snapshot(500).first().latencyMs)
    }

    @Test fun rejectsInvalidIdsAndDuplicatesAndFailsClosedOnClockRollback() {
        val history = ConnectionHistory()
        assertFalse(history.add("https://secret.example", true, 5, 10))
        assertTrue(history.add("node-0001", true, 5, 10))
        assertFalse(history.add("node-0001", false, null, 10))
        assertFalse(history.add("node-0001", false, null, 9))
        assertTrue(history.add("node-0002", false, null, 9)) // wall-clock rollback clears ambiguous future history
        assertEquals(listOf("node-0001", "node-0002"), history.snapshot(9).map { it.nodeId })
    }

    @Test fun ageWindowAndClockRollbackFailClosed() {
        val history = ConnectionHistory(maxAgeMs = 100)
        history.add("node-0001", true, 12, 100)
        assertTrue(history.snapshot(199).isNotEmpty())
        assertTrue(history.snapshot(200).isNotEmpty()) // exact retention boundary is inclusive
        assertTrue(history.snapshot(201).isEmpty())
        assertTrue(history.snapshot(50).isEmpty())
        assertTrue(history.add("node-0002", true, 5, 50))
        assertEquals(listOf("node-0002"), history.snapshot(50).map { it.nodeId })
        val restored = ConnectionHistory(maxAgeMs = 100)
        restored.restore("node-0001\t1\t12\t100", 50)
        assertTrue(restored.snapshot(200).isEmpty())
    }

    @Test fun clearAndMalformedRowsAreSafe() {
        val history = ConnectionHistory()
        history.restore("bad\nnode-0001\t3\t5\t100\nnode-0002\t0\t-1\t101", 200)
        assertEquals(1, history.size())
        assertFalse(history.snapshot(200).single().success)
        history.clear()
        assertTrue(history.encode().isEmpty())
        assertTrue(history.snapshot(200).isEmpty())
    }
}
