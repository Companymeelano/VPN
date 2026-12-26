package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class NetworkDnaTest {
    @Before fun reset() = NetworkDna.clear()
    private fun record(at: Long, ok: Boolean = true, latency: Long? = 100) =
        NetworkDna.record(NetworkDna.Kind.WIFI, at, ok, latency)
    @Test fun unknownKindsNeverCreateProfiles() { assertNull(NetworkDna.kind("private-wifi-name")) }
    @Test fun warmupAndDuplicateOrOutOfOrderCallbacksDoNotInventConfidence() {
        record(2); record(2); record(1)
        assertEquals(1, NetworkDna.current(NetworkDna.Kind.WIFI, 2)!!.rounds)
        assertNull(NetworkDna.current(NetworkDna.Kind.WIFI, 1))
    }
    @Test fun sustainedSlowingAndFailuresAreDetectedWithoutAttributingCause() {
        repeat(3) { record(it.toLong()) }
        repeat(3) { record(it + 3L, latency = 500) }
        assertEquals(NetworkDna.Condition.DEGRADED, NetworkDna.current(NetworkDna.Kind.WIFI, 6)!!.condition)
    }
    @Test fun spikeAloneDoesNotMeanSustainedSlowing() {
        repeat(5) { record(it.toLong()) }
        record(5, latency = 10000)
        assertEquals(NetworkDna.Condition.RESPONDING, NetworkDna.current(NetworkDna.Kind.WIFI, 6)!!.condition)
    }
    @Test fun expirationPrivacyResetAndTypeIsolation() {
        repeat(5) { record(it.toLong()) }
        assertNull(NetworkDna.current(NetworkDna.Kind.MOBILE, 5))
        assertNull(NetworkDna.current(NetworkDna.Kind.WIFI, 600005))
        assertNull(NetworkDna.current(NetworkDna.Kind.WIFI, 0))
        NetworkDna.clear()
        assertTrue(NetworkDna.profiles.value.isEmpty())
    }
    @Test fun observationsFromPreviousUnderlyingNetworkAreNotCarriedForward() {
        repeat(5) { record(it.toLong()) }
        assertEquals(NetworkDna.Condition.RESPONDING,
            NetworkDna.current(NetworkDna.Kind.WIFI, 5)!!.condition)
        NetworkDna.clear() // service invokes this when Android's primary Network changes
        assertNull(NetworkDna.current(NetworkDna.Kind.WIFI, 6))
        record(7, ok = false, latency = null)
        assertEquals(NetworkDna.Condition.LEARNING,
            NetworkDna.current(NetworkDna.Kind.WIFI, 7)!!.condition)
    }
    @Test fun memoryWindowIsBounded() {
        repeat(100) { record(it.toLong(), ok = it % 2 == 0, latency = null) }
        val summary = NetworkDna.current(NetworkDna.Kind.WIFI, 100)!!
        assertEquals(24, summary.rounds)
        assertNull(summary.medianMs)
        assertEquals(NetworkDna.Condition.DEGRADED, summary.condition)
    }
}
