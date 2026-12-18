package ir.meelano.vpn.net

import java.io.IOException
import java.net.Socket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedSocketsTest {
    @Test fun failureClosesSocketInsteadOfDiallingUnprotected() {
        val socket = Socket()
        try {
            ProtectedSockets.create({ false }, socket)
            throw AssertionError("Expected IOException")
        } catch (_: IOException) {
            assertTrue(socket.isClosed)
        }
    }
    @Test fun thrownProtectorStillClosesSocket() {
        val socket = Socket()
        try {
            ProtectedSockets.create({ throw IllegalStateException("test") }, socket)
            throw AssertionError("Expected exception")
        } catch (_: IllegalStateException) {
            assertTrue(socket.isClosed)
        }
    }
    @Test fun protectedSocketStaysOpenForCaller() {
        val socket = Socket()
        try {
            assertSame(socket, ProtectedSockets.create({ true }, socket))
            assertFalse(socket.isClosed)
        } finally {
            socket.close()
        }
    }
}
