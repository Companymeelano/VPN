package ir.meelano.vpn.net

import org.junit.Assert.*
import org.junit.Test

class AdaptiveDnsProbeTest {
    private val query = AdaptiveDnsProbe.query(1234)
    private fun response(): ByteArray {
        val header = query.copyOf().also { it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1 }
        return header + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4,
            192.toByte(), 0, 0, 170.toByte())
    }
    @Test fun acceptsExactKnownAnswer() { assertTrue(AdaptiveDnsProbe.validAnswer(response(), query)) }
    @Test fun rejectsMismatchesAndTruncation() {
        for (position in listOf(0, 12, response().lastIndex)) {
            val bad = response().also { it[position] = (it[position].toInt() xor 4).toByte() }
            assertFalse(AdaptiveDnsProbe.validAnswer(bad, query))
        }
        for (length in 0 until response().size) {
            assertFalse(AdaptiveDnsProbe.validAnswer(response().copyOf(length), query))
        }
    }
    @Test fun rejectsDnsErrorsAndTruncatedFlag() {
        assertFalse(AdaptiveDnsProbe.validAnswer(response().also { it[3] = 3 }, query))
        assertFalse(AdaptiveDnsProbe.validAnswer(response().also { it[2] = 0x83.toByte() }, query))
    }
}
