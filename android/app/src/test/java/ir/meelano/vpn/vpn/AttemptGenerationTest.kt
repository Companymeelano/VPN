package ir.meelano.vpn.vpn

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class AttemptGenerationTest {
    @Test fun currentAttemptCanContinue() = runBlocking {
        ensureCurrentAttempt(AtomicLong(2), 2)
    }

    @Test fun resultFromSupersededAttemptIsDiscarded() = runBlocking {
        val generation = AtomicLong(2)
        var rejected = false
        try {
            ensureCurrentAttempt(generation, 1)
        } catch (_: CancellationException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test fun cancelledAttemptCannotPublishEvenIfGenerationMatches() {
        var rejected = false
        try {
            runBlocking {
                cancel()
                ensureCurrentAttempt(AtomicLong(1), 1)
            }
        } catch (_: CancellationException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
