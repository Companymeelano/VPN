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
    @Test fun doesNotAcceptValidFirstAnswerWithMalformedTail() {
        val twoAnswers = response().also { it[7] = 2 }
        assertFalse(AdaptiveDnsProbe.validAnswer(twoAnswers, query))
        assertFalse(AdaptiveDnsProbe.validAnswer(response() + byteArrayOf(0), query))
    }
    @Test fun acceptsUncompressedOwnerAndRejectsCompressionLoop() {
        val uncompressed = response().copyOfRange(0, query.size) +
            query.copyOfRange(12, query.size - 4) + response().copyOfRange(query.size + 2, response().size)
        assertTrue(AdaptiveDnsProbe.validAnswer(uncompressed, query))
        val loop = response().also {
            it[query.size] = 0xc0.toByte()
            it[query.size + 1] = query.size.toByte()
        }
        assertFalse(AdaptiveDnsProbe.validAnswer(loop, query))
    }
    @Test fun boundedRandomMalformedMessagesNeverThrow() {
        val random = java.util.Random(7)
        repeat(2000) {
            val data = ByteArray(random.nextInt(512))
            random.nextBytes(data)
            if (data.size >= query.size) {
                query.copyInto(data)
                data[2] = 0x81.toByte(); data[3] = 0x80.toByte(); data[7] = 1
            }
            AdaptiveDnsProbe.validAnswer(data, query)
        }
    }

    @Test fun rejectsReservedBitAndMixedPoisonedAnswer() {
        assertFalse(AdaptiveDnsProbe.validAnswer(response().also { it[3] = 0xc0.toByte() }, query))
        val first = response().also { it[7] = 2 }
        val poisoned = response().copyOfRange(query.size, response().size).also { it[it.lastIndex] = 1 }
        assertFalse(AdaptiveDnsProbe.validAnswer(first + poisoned, query))
    }

}
