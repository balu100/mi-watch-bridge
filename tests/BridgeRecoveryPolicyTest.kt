package com.lindepuu.mibridge

import com.lindepuu.mibridge.service.BridgeReconnectBackoff
import com.lindepuu.mibridge.sleep.PostBudgetCleanupDeadline
import java.nio.file.Files

fun main() {
    val backoff = BridgeReconnectBackoff()
    check(!backoff.hasFailures)
    check(backoff.failed(1L) == 5_000L)
    check(backoff.hasFailures)
    // Seemingly successful but short binds still escalate the delay.
    backoff.connected(5_001L)
    check(backoff.failed(5_002L) == 30_000L)
    backoff.connected(35_002L)
    check(backoff.failed(35_003L) == 30_000L)
    backoff.connected(65_003L)
    check(backoff.failed(65_004L) == 300_000L)
    repeat(20) { check(backoff.failed(365_004L) == 300_000L) }
    // A lasting bind restores quick recovery even if its process later dies.
    backoff.connected(400_000L)
    check(backoff.failed(460_000L) == 5_000L)

    val dir = Files.createTempDirectory("sleep-cleanup-deadline-test").toFile()
    try {
        val file = dir.resolve("deadline")
        val hint = PostBudgetCleanupDeadline(file)
        var bootLookups = 0
        fun due(now: Long, boot: Int = 7) = hint.isDue(now) { ++bootLookups; boot }
        check(!due(100L) && bootLookups == 0)
        check(hint.publish(7, 200L))
        check(!due(199L) && bootLookups == 0)
        check(due(200L) && bootLookups == 1)
        check(!due(201L, 8))
        check(!due(201L, -1))
        check(hint.publish(-1, 200L))
        check(!due(201L))
        check(hint.publish(7, 300L))
        check(!due(299L) && due(300L))
        hint.clear()
        check(!due(300L))
        // Simulate an upgrade where pending OFF prefs exist but no hint was written.
        val restoredFromPrefs = PostBudgetCleanupDeadline(file)
        check(restoredFromPrefs.publish(7, 450L))
        check(!due(449L) && due(450L) && !due(450L, 8))
        file.writeText("interrupted or invalid")
        check(!due(400L))
    } finally {
        dir.deleteRecursively()
    }
    println("Bridge reconnect and screen-cleanup deadline policy: PASS")
}
