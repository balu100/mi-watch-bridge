package com.lindepuu.mibridge.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lindepuu.mibridge.sleep.AutoSleepDnd

/** Explicit non-exported, non-wakeup one-shot cleanup. */
class SleepDndExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        AutoSleepDnd.expire(context)
    }
}
