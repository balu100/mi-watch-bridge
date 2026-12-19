package com.lindepuu.mibridge.manager

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.lindepuu.mibridge.receiver.PostBudgetCleanupReceiver
import com.lindepuu.mibridge.service.KeepAliveService
import com.lindepuu.mibridge.sleep.AutoSleepDnd
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Settings and in-process lifecycle state for the Sleep DND service only. */
object BridgeManager {
    const val PREFS_NAME = KeepAliveService.PREFS_NAME
    private const val KEY_SLEEP_MONITOR = "sleep_monitor_enabled"
    private const val KEY_AUTO_DND = "auto_sleep_dnd_enabled"

    private val _statusVersion = MutableStateFlow(0L)
    val statusVersion: StateFlow<Long> = _statusVersion.asStateFlow()

    fun getDevicePrefs(context: Context): SharedPreferences {
        val storageContext = context.applicationContext.createDeviceProtectedStorageContext()
        return storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun notifyStatusChanged() {
        _statusVersion.value += 1L
    }

    // Standalone monitoring is a developer-only diagnostic mode.
    // The primary automation toggle changes both preferences together.
    fun isSleepMonitorEnabled(context: Context): Boolean =
        getDevicePrefs(context).getBoolean(KEY_SLEEP_MONITOR, false)

    fun setSleepMonitorEnabled(context: Context, enabled: Boolean) {
        getDevicePrefs(context).edit {
            putBoolean(KEY_SLEEP_MONITOR, enabled)
            if (!enabled) putBoolean(KEY_AUTO_DND, false)
        }
        if (enabled) PostBudgetCleanupReceiver.deadline(context).clear()
        else AutoSleepDnd.release(context, "monitor disabled")
        syncService(context)
        notifyStatusChanged()
    }

    fun isAutoDndEnabled(context: Context): Boolean =
        getDevicePrefs(context).getBoolean(KEY_AUTO_DND, false)

    fun setAutoDndEnabled(context: Context, enabled: Boolean) {
        if (enabled == isAutoDndEnabled(context) &&
            enabled == isSleepMonitorEnabled(context)) return
        if (enabled) AutoSleepDnd.prepare(context)
        getDevicePrefs(context).edit {
            putBoolean(KEY_AUTO_DND, enabled)
            putBoolean(KEY_SLEEP_MONITOR, enabled)
        }
        if (!enabled) AutoSleepDnd.release(context, "automation disabled")
        syncService(context)
        notifyStatusChanged()
    }

    fun shouldRunService(context: Context): Boolean =
        isSleepMonitorEnabled(context) || AutoSleepDnd.hasAutomaticCleanupPending(context)

    private fun syncService(context: Context) {
        if (shouldRunService(context)) {
            KeepAliveService.start(context, "settings_changed")
        } else {
            KeepAliveService.stop(context)
        }
    }

    enum class ForegroundStatus { NOT_RUNNING, RUNNING, PROMOTION_FAILED }

    object KeepAliveServiceRunningHolder {
        // Instance lifecycle for boot and app-open recovery, not a foreground status.
        @Volatile
        var running: Boolean = false

        // For display only; never drives startup or cleanup.
        @Volatile
        var foregroundStatus = ForegroundStatus.NOT_RUNNING
    }
}
