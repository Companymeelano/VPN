package ir.meelano.vpn.net

import java.io.IOException
import java.net.Socket

/** Never dial if Android could not exempt the socket from the app's VPN. */
internal object ProtectedSockets {
    fun create(protect: (Socket) -> Boolean, socket: Socket = Socket()): Socket {
        try {
            if (!protect(socket)) throw IOException("socket_protection_failed")
            return socket
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
        }
    }
}
