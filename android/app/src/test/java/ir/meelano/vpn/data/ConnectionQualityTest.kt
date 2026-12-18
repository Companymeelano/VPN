package ir.meelano.vpn.data

import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionQualityTest {
    @Test fun establishedReliabilityBeatsFastUnreliablePath() {
        assertTrue(ConnectionQuality.score(.95f, 40, 250) > ConnectionQuality.score(.1f, 40, 20))
    }
    @Test fun singleLuckyObservationDoesNotOverwhelmEstablishedHistory() {
        assertTrue(ConnectionQuality.score(.8f, 40, 120) > ConnectionQuality.score(1f, 1, 100))
    }
    @Test fun invalidValuesStayFinite() {
        assertTrue(ConnectionQuality.score(Float.NaN, -1, -5).isFinite())
    }
}
