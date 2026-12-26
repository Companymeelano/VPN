package ir.meelano.vpn.ui

import ir.meelano.vpn.vpn.ConnectPhase

/** Pure action mapping for the primary connect control; failed is retry, never disconnect. */
internal enum class ConnectTapAction { CONNECT, RETRY, DISCONNECT, IGNORE }

internal fun connectTapAction(phase: ConnectPhase): ConnectTapAction = when (phase) {
    is ConnectPhase.Connected -> ConnectTapAction.DISCONNECT
    is ConnectPhase.Failed -> ConnectTapAction.RETRY
    ConnectPhase.Idle -> ConnectTapAction.CONNECT
    else -> ConnectTapAction.IGNORE
}
