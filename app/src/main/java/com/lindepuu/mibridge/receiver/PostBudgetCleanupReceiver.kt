package com.lindepuu.mibridge.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import com.lindepuu.mibridge.manager.BridgeManager
import com.lindepuu.mibridge.sleep.AutoSleepDnd
import com.lindepuu.mibridge.sleep.PostBudgetCleanupDeadline
import java.io.File

/**
 * The Bridge can report a real screen-on after the Sleep service has stopped.
 * Only the default process checks DND ownership or calls the Zen APIs.
 */
class PostBudgetCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        if (BridgeManager.isSleepMonitorEnabled(context) ||
            !AutoSleepDnd.isCleanupPending(context) ||
            AutoSleepDnd.hasAutomaticCleanupPending(context)
        ) {
            deadline(context).clear()
            return
        }
        AutoSleepDnd.retryPending(context, "screen on (Bridge, after automatic retry budget)")
    }

    companion object {
        private const val ACTION = "com.lindepuu.mibridge.sleepdnd.action.POST_BUDGET_CLEANUP"

        internal fun deadline(context: Context): PostBudgetCleanupDeadline {
            val storage = context.applicationContext.createDeviceProtectedStorageContext()
            return PostBudgetCleanupDeadline(File(storage.noBackupFilesDir, "sleep_off_screen_retry"))
        }

        internal fun forwardIfDue(context: Context, hint: PostBudgetCleanupDeadline) {
            if (!hint.isDue(SystemClock.elapsedRealtime()) {
                runCatching {
                    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
                }.getOrDefault(-1)
            }) return
            context.sendBroadcast(Intent(context, PostBudgetCleanupReceiver::class.java).setAction(ACTION))
        }
    }
}
