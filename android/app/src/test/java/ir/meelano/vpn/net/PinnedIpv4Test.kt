package ir.meelano.vpn.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedIpv4Test {
    @Test fun acceptsOnlyFourCanonicalIpv4Octets() {
        assertEquals("1.1.1.1", parseIpv4Literal("1.1.1.1")?.hostAddress)
        assertNull(parseIpv4Literal("999.1.1.1"))
        assertNull(parseIpv4Literal("1.2.3"))
        assertNull(parseIpv4Literal("1.2.3.4.example"))
        assertNull(parseIpv4Literal("01.2.3.4"))
        assertNull(parseIpv4Literal("1.2.3.٤"))
        assertNull(parseIpv4Literal("2001:4860:4860::8888"))
    }

    @Test fun createsAddressWithoutAHostnameLookup() {
        val address = parseIpv4Literal("8.8.8.8")!!
        assertArrayEquals(byteArrayOf(8, 8, 8, 8), address.address)
    }

    @Test fun isV4OnlyRecognizesStrictIpv4Literals() {
        assertEquals(true, NetGuard.isV4("1.1.1.1"))
        assertEquals(false, NetGuard.isV4("example.com"))
        assertEquals(false, NetGuard.isV4("999.1.1.1"))
    }
}
