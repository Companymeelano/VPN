package ir.meelano.vpn.data

import org.junit.Assert.*
import org.junit.Test

class LocalAdvisorTest {
    private fun assess(state: LocalAdvisor.State, rounds: Int = 0, failed: Int = 0) =
        LocalAdvisor.assess(state, 3, rounds, failed)

    @Test fun idleNeverClaimsWorkingConnection() {
        assertEquals(listOf(LocalAdvisor.Advice.DNS_UNVERIFIED), assess(LocalAdvisor.State.IDLE))
    }
    @Test fun oldSuccessfulChecksCannotOverrideFailedConnection() {
        val advice = assess(LocalAdvisor.State.FAILED, 12, 0)
        assertTrue(advice.contains(LocalAdvisor.Advice.CONNECTION_FAILED))
        assertFalse(advice.contains(LocalAdvisor.Advice.HTTPS_RESPONDING))
    }
    @Test fun absentAndMalformedChecksAreUnknown() {
        for ((rounds, failed) in listOf(0 to 0, 1 to 2, 1 to -1)) {
            assertTrue(assess(LocalAdvisor.State.CONNECTED, rounds, failed)
                .contains(LocalAdvisor.Advice.NO_CHECKS))
        }
    }
    @Test fun failuresProduceLimitedDegradationAdvice() {
        assertTrue(assess(LocalAdvisor.State.CONNECTED, 5, 1)
            .contains(LocalAdvisor.Advice.CHECKS_DEGRADED))
        assertTrue(assess(LocalAdvisor.State.CONNECTED, 5, 0)
            .contains(LocalAdvisor.Advice.HTTPS_RESPONDING))
    }
    @Test fun missingServersAndPendingConnectionAreIndependent() {
        val advice = LocalAdvisor.assess(LocalAdvisor.State.CONNECTING, 0, 0, 0)
        assertTrue(advice.contains(LocalAdvisor.Advice.NO_SERVERS))
        assertTrue(advice.contains(LocalAdvisor.Advice.WAIT_FOR_CONNECTION))
        assertTrue(advice.contains(LocalAdvisor.Advice.DNS_UNVERIFIED))
    }
}
