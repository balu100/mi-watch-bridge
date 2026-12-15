package com.lindepuu.mibridge.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.lindepuu.mibridge.manager.BridgeManager
import com.lindepuu.mibridge.receiver.SleepDndExpiryReceiver

/**
 * Main-thread coordinator for the already tested Android 15+ app-associated
 * implicit Zen rule. Independent native/manual rules are never changed.
 * Manual app test controls and automation must not share the rule concurrently.
 */
object AutoSleepDnd {
    private const val KEY_DEADLINE = "auto_dnd_owned_until_elapsed"
    private const val MAX_DURATION_MS = 12L * 60 * 60 * 1000

    private fun prefs(context: Context) = BridgeManager.getDevicePrefs(context)
    private fun deadline(context: Context) = prefs(context).getLong(KEY_DEADLINE, 0L)
    fun hasPendingOwnership(context: Context): Boolean = deadline(context) != 0L

    private fun alarm(context: Context): AlarmManager =
        requireNotNull(context.getSystemService(AlarmManager::class.java)) { "AlarmManager unavailable" }
    private fun expiryIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 171, Intent(context, SleepDndExpiryReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun log(context: Context, event: String) {
        SleepMonitor.appendEvent(context, "Auto DND: " + event)
        BridgeManager.notifyStatusChanged()
    }

    // Explicit user opt-in: start with this app's rule OFF, including any
    // leftover manual test. Do not infer the effective global DND owner.
    fun prepare(context: Context) {
        if (hasPendingOwnership(context)) {
            check(release(context, "enable cleanup")) { "Previous app DND cleanup failed" }
        } else {
            SleepDndController.setEnabled(context, false)
        }
    }

    fun onState(context: Context, state: Int) {
        if (state == 4) {
            release(context, "state 4")
            return
        }
        if (state != 5 || !BridgeManager.isAutoDndEnabled(context) ||
            !BridgeManager.isSleepMonitorEnabled(context)) return
        if (hasPendingOwnership(context)) {
            log(context, "ON skipped; previous ownership/cleanup still pending")
            return
        }
        // Arm a one-shot, inexact NON-wakeup expiry before requesting ON.
        // Persist ownership first so a killed process can clean up on restart.
        // No exact alarm permission, new wake lock, repeating alarm or polling.
        val until = SystemClock.elapsedRealtime() + MAX_DURATION_MS
        try {
            if (!SleepDndController.hasAccess(context)) {
                log(context, "ON skipped; notification policy access missing")
                return
            }
            alarm(context).set(AlarmManager.ELAPSED_REALTIME, until, expiryIntent(context))
            check(prefs(context).edit().putLong(KEY_DEADLINE, until).commit()) {
                "Cannot persist DND ownership"
            }
            SleepDndController.setEnabled(context, true)
            log(context, "ON requested (state 5; best-effort 12h non-wakeup expiry)")
        } catch (e: Exception) {
            log(context, "ON failed: ${e.message}")
            if (hasPendingOwnership(context)) {
                release(context, "activation failure")
            } else {
                runCatching { alarm(context).cancel(expiryIntent(context)) }
            }
        }
    }

    // Only touch the app's rule if we previously requested ownership.
    // Keep the durable marker on failure; retry on later cleanup opportunities.
    fun release(context: Context, reason: String): Boolean {
        if (!hasPendingOwnership(context)) return true
        return try {
            SleepDndController.setEnabled(context, false)
            check(prefs(context).edit().remove(KEY_DEADLINE).commit()) {
                "Cannot clear DND ownership marker"
            }
            runCatching { alarm(context).cancel(expiryIntent(context)) }
            log(context, "OFF requested ($reason)")
            true
        } catch (e: Exception) {
            log(context, "OFF failed ($reason): ${e.message}; cleanup pending")
            false
        }
    }

    fun expire(context: Context) {
        val until = deadline(context)
        // A canceled alarm's queued delivery must not release a newer session.
        if (until != 0L && SystemClock.elapsedRealtime() >= until) {
            release(context, "maximum duration elapsed")
        }
    }
}
