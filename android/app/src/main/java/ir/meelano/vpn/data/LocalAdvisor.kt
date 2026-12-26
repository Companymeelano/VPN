package ir.meelano.vpn.data

/** Local rule-based advice, not a remote AI service or a claim to diagnose an ISP. */
object LocalAdvisor {
    enum class State { IDLE, CONNECTING, CONNECTED, FAILED }
    enum class Advice { NO_SERVERS, WAIT_FOR_CONNECTION, CONNECTION_FAILED, NO_CHECKS,
        CHECKS_DEGRADED, HTTPS_RESPONDING, DNS_UNVERIFIED }

    fun assess(state: State, usableServers: Int, rounds: Int, failedRounds: Int): List<Advice> {
        val result = mutableListOf<Advice>()
        if (usableServers <= 0) result += Advice.NO_SERVERS
        when (state) {
            State.IDLE -> Unit
            State.CONNECTING -> result += Advice.WAIT_FOR_CONNECTION
            State.FAILED -> result += Advice.CONNECTION_FAILED
            State.CONNECTED -> {
                val valid = rounds > 0 && failedRounds in 0..rounds
                result += when {
                    !valid -> Advice.NO_CHECKS
                    failedRounds > 0 -> Advice.CHECKS_DEGRADED
                    else -> Advice.HTTPS_RESPONDING
                }
            }
        }
        result += Advice.DNS_UNVERIFIED
        return result
    }
}
