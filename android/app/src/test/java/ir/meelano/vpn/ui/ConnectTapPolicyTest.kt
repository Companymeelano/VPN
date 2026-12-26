package ir.meelano.vpn.ui

import ir.meelano.vpn.vpn.ConnectPhase
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectTapPolicyTest {
    @Test fun connectedTapDisconnects() {
        assertEquals(ConnectTapAction.DISCONNECT, connectTapAction(ConnectPhase.Connected("node-12345678", 20)))
    }

    @Test fun failedTapRetriesInsteadOfClearingTheDesiredVpnState() {
        assertEquals(ConnectTapAction.RETRY, connectTapAction(ConnectPhase.Failed("no_internet_through_tunnel")))
    }

    @Test fun idleTapConnectsAndBusyTapDoesNotSupersedeAttempt() {
        assertEquals(ConnectTapAction.CONNECT, connectTapAction(ConnectPhase.Idle))
        assertEquals(ConnectTapAction.IGNORE, connectTapAction(ConnectPhase.Handshake(0.5f)))
    }
}
