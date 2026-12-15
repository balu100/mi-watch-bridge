package com.lindepuu.mibridge.sleep

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.Condition

/**
 * Shared app-associated DND API for manual verification and opt-in automation.
 * On Android 15+ with this app's target SDK, the platform owns the implicit
 * automatic Zen rule. ALL deactivates this app's rule, not other DND rules.
 * No global policy changes; priority mode inherits the existing policy.
 */
object SleepDndController {
    private fun manager(context: Context): NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    fun hasAccess(context: Context): Boolean =
        manager(context).isNotificationPolicyAccessGranted

    fun setEnabled(context: Context, enabled: Boolean) {
        // Do not invoke legacy global DND semantics on older devices.
        check(Build.VERSION.SDK_INT >= 35 && context.applicationInfo.targetSdkVersion >= 35) {
            "DND testing requires Android 15 or newer"
        }
        check(hasAccess(context)) { "Grant DND access first" }
        manager(context).setInterruptionFilter(
            if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
    }

    // The implicit rule ID is an AOSP implementation detail, verified in
    // dumpsys on Watch 5 .70. Public API only; unavailable readback is UNKNOWN.
    // Never use the global interruption filter to infer our rule's ownership.
    fun ownRuleState(context: Context): String {
        if (Build.VERSION.SDK_INT < 35) return "UNKNOWN"
        return try {
            val nm = manager(context)
            val id = "implicit_" + context.packageName
            if (!nm.isNotificationPolicyAccessGranted) return "UNKNOWN"
            when (nm.getAutomaticZenRuleState(id)) {
                Condition.STATE_TRUE -> "ACTIVE"
                Condition.STATE_FALSE -> "INACTIVE"
                Condition.STATE_UNKNOWN -> {
                    // A successful owned-rule listing can distinguish a
                    // missing ID from a visible rule with unknown state.
                    // OEMs may hide implicit rules; callers must require
                    // prior positive visibility before accepting absence.
                    val visible = nm.getAutomaticZenRules().containsKey(id)
                    if (!visible && nm.isNotificationPolicyAccessGranted)
                        "ABSENT_OR_HIDDEN" else "UNKNOWN"
                }
                else -> "UNKNOWN"
            }
        } catch (_: Exception) {
            "UNKNOWN"
        } catch (_: LinkageError) {
            "UNKNOWN"
        }
    }

    fun effectiveMode(context: Context): String =
        when (manager(context).currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "Off"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Priority"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Alarms only"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "Total silence"
            else -> "Unknown"
        }
}
