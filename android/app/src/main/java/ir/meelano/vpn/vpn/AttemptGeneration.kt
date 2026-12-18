package ir.meelano.vpn.vpn

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Discard results from blocking calls that completed after a disconnect or a newer attempt. */
internal suspend fun ensureCurrentAttempt(generation: AtomicLong, expected: Long) {
    currentCoroutineContext().ensureActive()
    if (generation.get() != expected) throw CancellationException("superseded")
}
