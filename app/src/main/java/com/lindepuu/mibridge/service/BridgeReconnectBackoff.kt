package com.lindepuu.mibridge.service

/** A short-lived successful bind does not erase the cost of a provider flap. */
internal class BridgeReconnectBackoff {
    private var failures = 0
    private var connectedAt: Long? = null

    val hasFailures: Boolean get() = failures != 0

    fun connected(now: Long) {
        connectedAt = now
    }

    fun failed(now: Long): Long {
        if (connectedAt?.let { now - it >= STABLE_CONNECTION_MS } == true) failures = 0
        connectedAt = null
        failures = (failures + 1).coerceAtMost(4)
        return when (failures) {
            1 -> 5_000L
            2, 3 -> 30_000L
            else -> 5 * 60_000L
        }
    }

    private companion object {
        const val STABLE_CONNECTION_MS = 60_000L
    }
}
