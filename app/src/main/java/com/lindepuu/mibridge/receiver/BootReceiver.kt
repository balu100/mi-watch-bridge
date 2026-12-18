package com.lindepuu.mibridge.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.lindepuu.mibridge.manager.BridgeManager
import com.lindepuu.mibridge.manager.ComplicationBridgeManager
import com.lindepuu.mibridge.service.ComplicationBridgeService
import com.lindepuu.mibridge.service.KeepAliveService
import com.lindepuu.mibridge.sleep.AutoSleepDnd

/**
 * Restarts the keep-alive foreground service after boot, after the app is
 * updated, and (via LOCKED_BOOT_COMPLETED) as early as possible on a locked
 * watch. The service does the binding itself; this receiver only starts it.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        Log.i(TAG, "Received $action")

        // On LOCKED_BOOT_COMPLETED the device is still locked: only
        // device-protected storage is available (BridgeManager reads its
        // toggle from deviceProtectedStorage, so this is safe). Starting a
        // foreground service from a boot receiver is one of the allowed cases.
        if (!BridgeManager.KeepAliveServiceRunningHolder.running) {
            // elapsedRealtime resets across reboot. A boot recovery may
            // bypass an old boot's deadline; subsequent service startup uses
            // endSession and respects the newly scheduled cleanup backoff.
            if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
                action == Intent.ACTION_BOOT_COMPLETED) {
                AutoSleepDnd.release(context, "boot recovery")
            } else {
                AutoSleepDnd.recoverSession(context, "update recovery")
            }
        }
        if (BridgeManager.shouldRunService(context)) {
            KeepAliveService.start(context, action)
        }
        if (ComplicationBridgeManager.isBridgeEnabled(context)) {
            ComplicationBridgeService.start(context, action)
        }
    }

    private companion object {
        const val TAG = "MiBridgeBoot"
    }
}
